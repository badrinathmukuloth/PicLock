package org.piclock.beta

import android.app.*
import android.os.*
import android.content.*
import android.graphics.*
import android.security.keystore.*
import android.view.*
import android.widget.*
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.*
import javax.crypto.spec.*
import kotlin.math.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("piclock", MODE_PRIVATE) }
    private val random = SecureRandom()
    private var photo: Bitmap? = null
    private var digit = 0
    private var tx = .5f
    private var ty = .5f
    private var authenticated = false
    private var generation = 0
    private val handler = Handler(Looper.getMainLooper())
    private val photoFile by lazy { File(filesDir, "wallpaper.jpg") }
    private val secretFile by lazy { File(filesDir, "secret.bin") }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        photo = BitmapFactory.decodeFile(photoFile.path)
        lock()
    }
    private fun key(): javax.crypto.SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("piclock-v1", null) as? javax.crypto.SecretKey)?.let { return it }
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("piclock-v1", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }
    private fun save() {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val bytes = ByteBuffer.allocate(12).putInt(digit).putFloat(tx).putFloat(ty).array()
        val encrypted = cipher.doFinal(bytes)
        val atomic = android.util.AtomicFile(secretFile)
        val stream = atomic.startWrite()
        try { stream.write(cipher.iv + encrypted); atomic.finishWrite(stream) } catch(e: Exception) { atomic.failWrite(stream); throw e }
        bytes.fill(0)
    }
    private fun loadSecret() {
        val data = android.util.AtomicFile(secretFile).readFully()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data.copyOfRange(0,12))) }
        val plain = cipher.doFinal(data.copyOfRange(12,data.size))
        val b = ByteBuffer.wrap(plain); digit=b.int; tx=b.float; ty=b.float; plain.fill(0)
    }
    private fun screen(title: String, detail: String, action: String, callback: () -> Unit) {
        generation++
        val layout = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER; setPadding(32,64,32,64); setBackgroundColor(Color.rgb(15,24,38)) }
        layout.addView(TextView(this).apply { text=title; textSize=32f; setTextColor(0xff80e7bd.toInt()); gravity=Gravity.CENTER })
        layout.addView(TextView(this).apply { text=detail; textSize=17f; setPadding(0,32,0,32); gravity=Gravity.CENTER })
        layout.addView(Button(this).apply { text=action; setOnClickListener { callback() } })
        setContentView(layout)
    }
    private fun deviceAuth() {
        val km=getSystemService(KeyguardManager::class.java)
        if (!km.isDeviceSecure) { Toast.makeText(this,"Enable a secure Android screen lock first.",Toast.LENGTH_LONG).show(); return }
        @Suppress("DEPRECATION")
        startActivityForResult(km.createConfirmDeviceCredentialIntent("PicLock", "Confirm device credentials"), 10)
    }
    private fun lock() {
        authenticated=false
        if (!secretFile.exists()) { screen("PicLock", "Private picture authentication • Beta\nSet up using your Android device credentials.", "Set up", ::deviceAuth); return }
        try { loadSecret(); showGrid(false) } catch(e: Exception) { screen("PicLock", "Credential unavailable. Confirm Android credentials to reset.", "Recover", ::deviceAuth) }
    }
    private fun setup() {
        screen("Choose wallpaper", "Use a personal photo or the built-in landscape.", "Choose photo") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type="image/*"; addCategory(Intent.CATEGORY_OPENABLE) }, 11)
        }
        (findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as LinearLayout).addView(Button(this).apply { text="Use built-in landscape"; setOnClickListener { photo=null; photoFile.delete(); chooseDigit() } })
    }
    private fun chooseDigit() {
        AlertDialog.Builder(this).setTitle("Choose secret digit").setItems(Array(10){it.toString()}) { _, n -> digit=n; showGrid(true) }.setOnCancelListener { lock() }.show()
    }
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request,result,data)
        if(result!=RESULT_OK) { lock(); return }
        if(request==10) { setup() }
        if(request==11) {
            try {
                val uri=data?.data ?: return
                val source=ImageDecoder.createSource(contentResolver,uri)
                photo=ImageDecoder.decodeBitmap(source) { decoder, info, _ -> val scale=max(1.0,max(info.size.width,info.size.height)/1600.0); decoder.setTargetSize(max(1,(info.size.width/scale).toInt()),max(1,(info.size.height/scale).toInt())); decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE }
                photoFile.outputStream().use { photo!!.compress(Bitmap.CompressFormat.JPEG,90,it) }; chooseDigit()
            } catch(e: Exception) { lock() }
        }
    }
    private fun showGrid(setup: Boolean) {
        generation++
        val layout=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(0xff101827.toInt()); setPadding(0,48,0,32) }
        val status=TextView(this).apply { text=if(setup) "Tap your secret location" else "Drag the numbers • release to verify"; gravity=Gravity.CENTER; textSize=17f; setPadding(12,24,12,24) }
        layout.addView(status)
        layout.addView(GridView(setup,status),LinearLayout.LayoutParams(-1,0,1f))
        layout.addView(Button(this).apply { text=if(setup) "Cancel" else "Recover / reset"; setOnClickListener { if(setup) lock() else deviceAuth() } })
        setContentView(layout)
    }
    private fun success() {
        authenticated=true; prefs.edit().remove("failures").remove("until").commit()
        screen("Unlocked", "Picture password verified.\nThis unlocks PicLock only.", "Lock again", ::lock)
        (findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as LinearLayout).addView(Button(this).apply { text="Change picture password"; setOnClickListener { deviceAuth() } })
    }
    override fun onStop() { super.onStop(); if(authenticated) lock() }
    inner class GridView(private val setup: Boolean, private val status: TextView): View(this@MainActivity) {
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        private var seed=ByteArray(32).also(random::nextBytes)
        private val mac=Mac.getInstance("HmacSHA256")
        private val cache=object: LinkedHashMap<Pair<Long,Long>,Int>(512,.75f,true) { override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<Long,Long>,Int>?)=size>2048 }
        private var ox=0.0; private var oy=0.0
        private var lastX=0f; private var lastY=0f; private var travel=0f
        private var active=false
        private val cell get()=min(width/6.0,height/9.0).coerceAtLeast(1.0)
        init { mac.init(SecretKeySpec(seed,"HmacSHA256")); isClickable=true; contentDescription="Picture password grid" }
        private fun number(x:Long,y:Long):Int = cache.getOrPut(x to y) {
            val hash=mac.doFinal(ByteBuffer.allocate(16).putLong(x).putLong(y).array())
            (ByteBuffer.wrap(hash).int.toLong() and 0xffffffffL).rem(10).toInt()
        }
        private fun shuffle() { seed=ByteArray(32).also(random::nextBytes); mac.init(SecretKeySpec(seed,"HmacSHA256")); cache.clear(); ox=0.0; oy=0.0; invalidate() }
        override fun onDraw(c:Canvas) {
            super.onDraw(c); val w=width.toFloat(); val h=height.toFloat(); if(w<=0||h<=0)return
            val image=photo
            if(image!=null) {
                val scale=max(w/image.width,h/image.height); val dw=image.width*scale; val dh=image.height*scale
                c.drawBitmap(image,null,RectF((w-dw)/2,(h-dh)/2,(w+dw)/2,(h+dh)/2),p)
            } else {
                p.shader=LinearGradient(0f,0f,0f,h,0xff172944.toInt(),0xff83b2bd.toInt(),Shader.TileMode.CLAMP); c.drawRect(0f,0f,w,h,p); p.shader=null
                p.color=0xffffe6ac.toInt(); c.drawCircle(w*.74f,h*.19f,w*.09f,p)
                p.color=0xff29475a.toInt(); c.drawPath(Path().apply { moveTo(0f,h*.7f); lineTo(w*.32f,h*.32f); lineTo(w*.6f,h*.65f); lineTo(w*.82f,h*.43f); lineTo(w,h*.62f); lineTo(w,h); lineTo(0f,h); close() },p)
            }
            if(setup)return
            p.color=Color.WHITE; p.textSize=(cell*.43).toFloat(); p.textAlign=Paint.Align.CENTER; p.setShadowLayer(3f,0f,1f,Color.BLACK)
            val s=cell
            for(i in floor(-ox/s).toLong()-1..ceil((w-ox)/s).toLong()+1) for(j in floor(-oy/s).toLong()-1..ceil((h-oy)/s).toLong()+1) {
                c.drawText(number(i,j).toString(),(i*s+ox).toFloat(),(j*s+oy-(p.ascent()+p.descent())/2).toFloat(),p)
            }; p.clearShadowLayer()
        }
        override fun onTouchEvent(e:MotionEvent):Boolean {
            when(e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { active=true; lastX=e.x; lastY=e.y; travel=0f; return true }
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> { active=false; shuffle(); return true }
                MotionEvent.ACTION_MOVE -> { if(active&&!setup) { val dx=e.x-lastX; val dy=e.y-lastY; ox+=dx; oy+=dy; travel+=hypot(dx,dy); lastX=e.x; lastY=e.y; invalidate() }; return true }
                MotionEvent.ACTION_UP -> {
                    if(!active)return true; active=false; performClick()
                    if(setup) { tx=(e.x/width).coerceIn(0f,1f); ty=(e.y/height).coerceIn(0f,1f); try { save(); prefs.edit().clear().commit(); lock() } catch(ex:Exception) { status.text="Unable to save credential" }; return true }
                    if(System.currentTimeMillis()<prefs.getLong("until",0)) { status.text="Try again after cooldown"; shuffle(); return true }
                    if(travel<8*resources.displayMetrics.density) { shuffle(); return true }
                    val s=cell; val x=tx*width; val y=ty*height; val i=round((x-ox)/s).toLong(); val j=round((y-oy)/s).toLong()
                    val gx=i*s+ox; val gy=j*s+oy
                    val ok=gx>=0&&gx<=width&&gy>=0&&gy<=height&&hypot(gx-x,gy-y)<=s*.22&&number(i,j)==digit
                    if(ok) success() else { val failures=prefs.getInt("failures",0)+1; val delay=if(failures>=5) 30_000L else 0L; prefs.edit().putInt("failures",failures).putLong("until",System.currentTimeMillis()+delay).commit(); status.text=if(delay>0) "Try again after cooldown" else "Authentication failed"; shuffle() }; return true
                }
            }; return true
        }
        override fun performClick():Boolean { super.performClick(); return true }
    }
}
