package vn.qlc.mobile

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.core.app.ActivityCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var web: WebView
    private val worker = Executors.newSingleThreadExecutor()
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val siteHost = "headless-fgveksgncir-hoangvuongng-140c.wix-site-host.com"
    private var pendingCallback: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.databaseEnabled = true
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        web.settings.javaScriptCanOpenWindowsAutomatically = false
        web.settings.setSupportMultipleWindows(false)
        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                if (android.net.Uri.parse(url).host == siteHost) injectPrinterIntegration()
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                if (uri.scheme == "https" && (uri.host == siteHost || uri.host == "www.wixapis.com" || uri.host == "wix.com" || uri.host?.endsWith(".wix.com") == true)) return false
                if (uri.scheme == "https" && uri.host != null) {
                    return try {
                        startActivity(Intent(Intent.ACTION_VIEW, uri))
                        true
                    } catch (_: Exception) {
                        Toast.makeText(this@MainActivity, "Không mở được liên kết ngoài", Toast.LENGTH_SHORT).show()
                        true
                    }
                }
                return true
            }
        }
        web.addJavascriptInterface(QLCPrinterBridge(), "QLCPrinter")
        setContentView(web)
        web.loadUrl("https://$siteHost/")
    }

    private fun injectPrinterIntegration() {
        val script = """
            (function(){
              if(window.__qlcNativePrinterReady)return;
              window.__qlcNativePrinterReady=true;
              const callbacks={};
              let serial=0;
              window.onQLCPrinterResult=function(id,raw){
                const done=callbacks[id]; if(!done)return; delete callbacks[id];
                try{done(JSON.parse(raw));}catch(e){done({success:false,message:"Phản hồi máy in không hợp lệ"});}
              };
              function nativeCall(method,...args){
                return new Promise(resolve=>{
                  const id="qlc-"+(++serial)+"-"+Date.now();
                  callbacks[id]=resolve;
                  try{window.QLCPrinter[method](...args,id);}catch(e){delete callbacks[id];resolve({success:false,message:e.message||"Không gọi được Bluetooth"});}
                });
              }
              function showPrinterPicker(){
                nativeCall("requestBluetoothPermission").then(permission=>{
                  if(!permission.success){alert(permission.message||"Chưa được cấp quyền Bluetooth");return;}
                  return nativeCall("pairedPrinters");
                }).then(result=>{
                  if(!result)return;
                  if(!result.success){alert(result.message||"Không đọc được máy in Bluetooth");return;}
                  const devices=result.data||[];
                  if(!devices.length){
                    if(confirm("Chưa thấy máy in đã ghép đôi. Mở cài đặt Bluetooth Android để ghép đôi MPT-II?"))window.QLCPrinter.openBluetoothSettings();
                    return;
                  }
                  const choices=devices.map((d,i)=>(i+1)+". "+d.name+" ("+d.address+")").join("\\n");
                  const answer=prompt("Chọn máy in đã ghép đôi:\\n"+choices+"\\n\\nNhập số thứ tự:");
                  const index=Number(answer)-1;
                  if(!Number.isInteger(index)||index<0||index>=devices.length)return;
                  const d=devices[index];
                  nativeCall("savePrinter",d.address,d.name).then(saved=>alert(saved.message||"Đã lưu máy in"));
                });
              }
              const originalConnect=document.getElementById("connectPrinterButton");
              if(originalConnect){
                const connect=originalConnect.cloneNode(true);
                originalConnect.replaceWith(connect);
                connect.textContent="🖨 Chọn máy in Bluetooth";
                connect.addEventListener("click",function(e){e.preventDefault();e.stopImmediatePropagation();showPrinterPicker();});
              }
              const nativeFetch=window.fetch.bind(window);
              window.fetch=function(input,init){
                const url=typeof input==="string"?input:(input&&input.url)||"";
                if(url.indexOf("http://localhost:9100/print")===0){
                  let payload={};
                  try{payload=JSON.parse((init&&init.body)||"{}");}catch(e){return Promise.reject(new Error("Dữ liệu hóa đơn không hợp lệ"));}
                  const image=(payload.content||[]).find(x=>x.type==="image"&&x.base64);
                  if(!image)return Promise.reject(new Error("Không tìm thấy ảnh hóa đơn"));
                  return nativeCall("printPng",image.base64).then(result=>{
                    if(!result.success)throw new Error(result.message||"Không in được hóa đơn");
                    return new Response(JSON.stringify({status:"printed",jobId:"Bluetooth"}),{status:200,headers:{"Content-Type":"application/json"}});
                  });
                }
                return nativeFetch(input,init);
              };
            })();
        """.trimIndent()
        web.evaluateJavascript(script, null)
    }

    private fun hasBluetoothPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestBluetoothPermission(callbackId: String) {
        pendingCallback = callbackId
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBluetoothPermission()) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 4101)
        } else {
            sendResult(callbackId, true, "Đã có quyền Bluetooth", null)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 4101) {
            val id = pendingCallback ?: return
            pendingCallback = null
            val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            sendResult(id, granted, if (granted) "Đã cấp quyền Bluetooth" else "Bạn chưa cấp quyền Bluetooth", null)
        }
    }

    inner class QLCPrinterBridge {
        @JavascriptInterface fun requestBluetoothPermission(callbackId: String) = runOnUiThread { this@MainActivity.requestBluetoothPermission(callbackId) }

        @JavascriptInterface fun pairedPrinters(callbackId: String) {
            if (!hasBluetoothPermission()) { requestBluetoothPermission(callbackId); return }
            try {
                val adapter = BluetoothAdapter.getDefaultAdapter()
                if (adapter == null) { sendResult(callbackId, false, "Điện thoại không có Bluetooth", null); return }
                if (!adapter.isEnabled) { sendResult(callbackId, false, "Hãy bật Bluetooth trên điện thoại", null); return }
                val devices = JSONArray()
                for (device: BluetoothDevice in adapter.bondedDevices) {
                    val name = device.name ?: ""
                    if (name.contains("MPT", true) || name.contains("PRINTER", true) || name.contains("POS", true)) {
                        devices.put(JSONObject().put("name", name).put("address", device.address))
                    }
                }
                sendResult(callbackId, true, "Đã đọc danh sách thiết bị đã ghép đôi", devices)
            } catch (e: Exception) { sendResult(callbackId, false, e.message ?: "Không đọc được Bluetooth", null) }
        }

        @JavascriptInterface fun openBluetoothSettings() {
            runOnUiThread { startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) }
        }

        @JavascriptInterface fun printPng(base64Png: String, callbackId: String) {
            if (!hasBluetoothPermission()) { requestBluetoothPermission(callbackId); return }
            worker.execute {
                try {
                    val address = getSharedPreferences("qlc_printer", MODE_PRIVATE).getString("address", null)
                    if (address.isNullOrBlank()) throw IllegalStateException("Chưa chọn máy in. Hãy vào Cài đặt máy in trước.")
                    val adapter = BluetoothAdapter.getDefaultAdapter() ?: throw IllegalStateException("Không tìm thấy Bluetooth")
                    val device = adapter.getRemoteDevice(address)
                    val png = android.util.Base64.decode(base64Png, android.util.Base64.DEFAULT)
                    val bitmap = BitmapFactory.decodeByteArray(png, 0, png.size) ?: throw IllegalArgumentException("Ảnh hóa đơn không hợp lệ")
                    try {
                        val socket = connect(device)
                        socket.use { s ->
                            s.outputStream.use { out ->
                                out.write(byteArrayOf(0x1b, 0x40))
                                writeRaster(bitmap, out)
                                out.write(byteArrayOf(0x0a, 0x0a, 0x0a))
                                out.flush()
                            }
                        }
                    } finally {
                        if (!bitmap.isRecycled) bitmap.recycle()
                    }
                    sendResult(callbackId, true, "Đã gửi hóa đơn trực tiếp đến máy in", null)
                } catch (e: Exception) {
                    sendResult(callbackId, false, e.message ?: "Không thể kết nối máy in", null)
                }
            }
        }

        @JavascriptInterface fun savePrinter(address: String, name: String, callbackId: String) {
            if (!hasBluetoothPermission()) { requestBluetoothPermission(callbackId); return }
            try {
                val device = BluetoothAdapter.getDefaultAdapter()?.getRemoteDevice(address)
                    ?: throw IllegalStateException("Không tìm thấy thiết bị")
                if (device.bondState != BluetoothDevice.BOND_BONDED) throw IllegalStateException("Hãy ghép đôi MPT-II trong cài đặt Bluetooth Android trước")
                getSharedPreferences("qlc_printer", MODE_PRIVATE).edit().putString("address", address).putString("name", name).apply()
                sendResult(callbackId, true, "Đã lưu máy in $name", null)
            } catch (e: Exception) { sendResult(callbackId, false, e.message ?: "Không lưu được máy in", null) }
        }
    }

    private fun connect(device: BluetoothDevice): BluetoothSocket {
        try { BluetoothAdapter.getDefaultAdapter()?.cancelDiscovery() } catch (_: Exception) {}
        var socket: BluetoothSocket? = null
        try {
            socket = device.createRfcommSocketToServiceRecord(sppUuid)
            socket.connect()
            return socket
        } catch (first: Exception) {
            try { socket?.close() } catch (_: Exception) {}
            val fallback = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType).invoke(device, 1) as BluetoothSocket
            fallback.connect()
            return fallback
        }
    }

    private fun writeRaster(source: Bitmap, out: java.io.OutputStream) {
        val targetWidth = 384
        val scaled = if (source.width == targetWidth) source else Bitmap.createScaledBitmap(source, targetWidth, (source.height.toFloat() * targetWidth / source.width).toInt(), true)
        val widthBytes = (scaled.width + 7) / 8
        var y = 0
        while (y < scaled.height) {
            val rows = minOf(128, scaled.height - y)
            val raster = ByteArray(widthBytes * rows)
            for (ry in 0 until rows) {
                for (x in 0 until scaled.width) {
                    val pixel = scaled.getPixel(x, y + ry)
                    val gray = (android.graphics.Color.red(pixel) * 299 + android.graphics.Color.green(pixel) * 587 + android.graphics.Color.blue(pixel) * 114) / 1000
                    if (gray < 190) raster[ry * widthBytes + (x shr 3)] = (raster[ry * widthBytes + (x shr 3)].toInt() or (0x80 shr (x and 7))).toByte()
                }
            }
            val header = byteArrayOf(0x1d, 0x76, 0x30, 0x00, (widthBytes and 0xff).toByte(), ((widthBytes shr 8) and 0xff).toByte(), (rows and 0xff).toByte(), ((rows shr 8) and 0xff).toByte())
            out.write(header)
            out.write(raster)
            y += rows
        }
        if (scaled !== source) scaled.recycle()
    }

    private fun sendResult(callbackId: String, success: Boolean, message: String, data: JSONArray?) {
        val result = JSONObject().put("success", success).put("message", message)
        if (data != null) result.put("data", data)
        runOnUiThread {
            val script = "window.onQLCPrinterResult && window.onQLCPrinterResult(${JSONObject.quote(callbackId)}, ${JSONObject.quote(result.toString())});"
            web.evaluateJavascript(script, null)
        }
    }

    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }
}
