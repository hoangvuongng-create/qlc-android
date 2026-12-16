package vn.qlc.mobile

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.PermissionRequest
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.core.app.ActivityCompat
import org.json.JSONArray
import org.json.JSONObject
import HPRTAndroidSDK.HPRTPrinterHelper
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var web: WebView
    private val worker = Executors.newSingleThreadExecutor()
    private val siteHost = "headless-fgveksgncir-hoangvuongng-140c.wix-site-host.com"
    private var pendingCallback: String? = null
    private var pendingWebPermission: PermissionRequest? = null
    // Keep the HPRT Bluetooth port open after PrintBitmap: the SDK return value only confirms data was sent.
    private var connectedPrinterAddress: String? = null
    // HPRTPrinterHelper owns static SDK state; initialize it once, not once per print job.
    private var hprtInitialized = false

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
        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    val wantsAudio = request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                    if (wantsAudio && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        pendingWebPermission = request
                        ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.RECORD_AUDIO), 4102)
                    } else {
                        val allowed = request.resources.filter { it == PermissionRequest.RESOURCE_AUDIO_CAPTURE }
                        if (allowed.isNotEmpty()) request.grant(allowed.toTypedArray()) else request.deny()
                    }
                }
            }
            override fun onPermissionRequestCanceled(request: PermissionRequest) {
                if (pendingWebPermission === request) pendingWebPermission = null
            }
        }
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
        // Android 12+ requires runtime Nearby devices permissions even when targetSdk is 30.
        // The HPRT SDK also calls BluetoothAdapter.cancelDiscovery(), so SCAN must be granted.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        }
        return checkSelfPermission(Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_ADMIN) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestBluetoothPermission(callbackId: String) {
        pendingCallback = callbackId
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBluetoothPermission()) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN), 4101)
        } else {
            sendResult(callbackId, true, "Đã có quyền Bluetooth", null)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 4101) {
            val id = pendingCallback ?: return
            pendingCallback = null
            val granted = hasBluetoothPermission()
            sendResult(id, granted, if (granted) "Đã cấp quyền Bluetooth" else "Cần cấp cả quyền thiết bị lân cận và quét Bluetooth", null)
        } else if (requestCode == 4102) {
            val request = pendingWebPermission
            pendingWebPermission = null
            if (request != null) {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                } else {
                    request.deny()
                }
            }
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
                    val png = android.util.Base64.decode(base64Png, android.util.Base64.DEFAULT)
                    val bitmap = BitmapFactory.decodeByteArray(png, 0, png.size) ?: throw IllegalArgumentException("Ảnh hóa đơn không hợp lệ")
                    try {
                        // The SDK helper has static process-wide state. Reconstructing it for each receipt
                        // can reset the active transport while the Bluetooth port is still open.
                        if (!hprtInitialized) {
                            HPRTPrinterHelper(applicationContext, "MPT-II")
                            hprtInitialized = true
                        }
                        // Reuse the port for this printer. Do not close immediately after PrintBitmap:
                        // HPRT's official sample keeps the port open after sending the bitmap.
                        if (connectedPrinterAddress != address) {
                            if (connectedPrinterAddress != null) {
                                HPRTPrinterHelper.PortClose()
                                connectedPrinterAddress = null
                            }
                            val openResult = HPRTPrinterHelper.PortOpen("Bluetooth," + address)
                            if (openResult != 0) {
                                throw IllegalStateException("HPRT không kết nối được MPT-II (mã $openResult)")
                            }
                            connectedPrinterAddress = address
                        }
                        val printResult = HPRTPrinterHelper.PrintBitmap(bitmap, 0, 0, 203)
                        // The official HPRT sample treats only a positive PrintBitmap result as success.
                        if (printResult <= 0) {
                            throw IllegalStateException("HPRT SDK báo gửi ảnh thất bại (mã $printResult)")
                        }
                        val feedResult = HPRTPrinterHelper.PrintAndFeed(18)
                        // PrintAndFeed follows the SDK manual: any result except -1 is success.
                        if (feedResult == -1) {
                            throw IllegalStateException("Máy in nhận ảnh nhưng lệnh nạp giấy báo lỗi")
                        }
                    } finally {
                        if (!bitmap.isRecycled) bitmap.recycle()
                    }
                    sendResult(callbackId, true, "Đã gửi hóa đơn đến máy in MPT-II", null)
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
        try { if (connectedPrinterAddress != null) HPRTPrinterHelper.PortClose() } catch (_: Exception) {}
        connectedPrinterAddress = null
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }
}
