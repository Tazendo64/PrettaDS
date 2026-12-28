package com.prettads.emu

import android.graphics.Bitmap
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

object PrettaCompanionAndTranslator {

    // 1. PANTALLA TACTIL REMOTA POR WI-FI (USA OTRO MOVIL O NAVEGADOR COMO PANTALLA INFERIOR DS/3DS)
    private val companionRunning = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    @Volatile var latestBottomScreenJpeg: ByteArray = ByteArray(0)

    fun updateBottomScreenFrame(bitmap: Bitmap) {
        if (!companionRunning.get()) return
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, baos)
        latestBottomScreenJpeg = baos.toByteArray()
    }

    fun startWiFiSecondScreen(port: Int = 8899) {
        if (companionRunning.getAndSet(true)) return
        thread(name = "PrettaSecondScreenHTTP") {
            try {
                serverSocket = ServerSocket(port)
                val html = """<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no">
                <title>PrettaDS Touch Companion</title><style>body{margin:0;background:#000;display:flex;justify-content:center;align-items:center;height:100vh}
                img{width:100vw;max-width:640px;border:2px solid #58a6ff;touch-action:none}</style></head><body>
                <img id="scr" src="/frame.jpg" />
                <script>
                const img=document.getElementById('scr');
                setInterval(()=>{img.src='/frame.jpg?t='+Date.now();},80);
                function sendTouch(e,down){
                  const r=img.getBoundingClientRect();
                  const t=e.touches?e.touches[0]:e;
                  const x=Math.round(((t.clientX-r.left)/r.width)*256);
                  const y=Math.round(((t.clientY-r.top)/r.height)*192);
                  fetch('/touch?x='+x+'&y='+y+'&d='+(down?1:0));
                }
                img.addEventListener('pointerdown',e=>sendTouch(e,true));
                img.addEventListener('pointermove',e=>{if(e.buttons)sendTouch(e,true);});
                img.addEventListener('pointerup',e=>sendTouch(e,false));
                </script></body></html>""".toByteArray()

                while (companionRunning.get()) {
                    val client = serverSocket?.accept() ?: break
                    thread {
                        try {
                            val req = client.getInputStream().bufferedReader().readLine() ?: ""
                            val out = client.getOutputStream()
                            when {
                                req.startsWith("GET /frame.jpg") -> {
                                    val jpg = latestBottomScreenJpeg
                                    out.write("HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: ${jpg.size}\r\n\r\n".toByteArray())
                                    out.write(jpg)
                                }
                                req.startsWith("GET /touch?") -> {
                                    val q = req.substringAfter("?").substringBefore(" ")
                                    val params = q.split("&").associate {
                                        val kv = it.split("=")
                                        kv[0] to (kv.getOrNull(1)?.toIntOrNull() ?: 0)
                                    }
                                    PrettaCoreBridge.nativeTouch((params["d"] ?: 0) == 1, (params["x"] ?: 0).toFloat(), (params["y"] ?: 0).toFloat())
                                    out.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nOK".toByteArray())
                                }
                                else -> {
                                    out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${html.size}\r\n\r\n".toByteArray())
                                    out.write(html)
                                }
                            }
                            out.flush()
                            client.close()
                        } catch (_: Exception) {}
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun stopWiFiSecondScreen() {
        companionRunning.set(false)
        try { serverSocket?.close() } catch (_: Exception) {}
    }

    // 2. TRADUCTOR INSTANTANEO DE DIALOGOS EN PANTALLA (JPN -> ESP)
    fun translateDialogSnapshot(bitmap: Bitmap, sourceLang: String = "ja", targetLang: String = "es", onResult: (String) -> Unit) {
        thread(name = "PrettaLiveTranslator") {
            try {
                // Recorta el tercio inferior donde aparecen los cuadros de dialogo en RPGs (Pokemon, Mother 3, etc.)
                val h = bitmap.height
                val dialogCrop = Bitmap.createBitmap(bitmap, 0, (h * 0.62).toInt(), bitmap.width, (h * 0.38).toInt())
                val baos = ByteArrayOutputStream()
                dialogCrop.compress(Bitmap.CompressFormat.PNG, 90, baos)
                dialogCrop.recycle()
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

                // Envia al endpoint de traduccion OCR del Servidor Maestro PrettaDS
                val payload = JSONObject().apply {
                    put("image_b64", b64)
                    put("src", sourceLang)
                    put("dst", targetLang)
                }.toString()

                val conn = (URL("http://127.0.0").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    connectTimeout = 3000
                    doOutput = true
                }
                conn.outputStream.use { it.write(payload.toByteArray()) }
                val resp = conn.inputStream.bufferedReader().readText()
                val translated = JSONObject(resp).optString("translated_text", "Traducción lista")
                onResult(translated)
            } catch (_: Exception) {
                onResult("Conecta el Servidor Maestro para OCR en vivo (JPN -> ESP)")
            }
        }
    }
}
