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
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                if (uri.scheme == "https" && (uri.host == siteHost || uri.host == "www.wixapis.com" || uri.host == "wix.com" || uri.host?.endsWith(".wix.com") == true)) return false
                if (uri.scheme == "https") {
                    Toast.makeText(this@MainActivity, "Liên kết ngoài được mở bằng trình duyệt", Toast.LENGTH_SHORT).show()
                }
                return uri.host != siteHost
            }
        }
        web.addJavascriptInterface(QLCPrinterBridge(), "QLCPrinter")
        setContentView(web)
        web.loadUrl("https://$siteHost/")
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
                    val socket = connect(device)
                    socket.use { s ->
                        s.outputStream.use { out ->
                            out.write(byteArrayOf(0x1b, 0x40))
                            writeRaster(bitmap, out)
                            out.write(byteArrayOf(0x0a, 0x0a, 0x0a))
                            out.flush()
                        }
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
        source.recycle()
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
