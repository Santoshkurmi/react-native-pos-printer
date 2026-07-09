package com.reactnativeposprinter

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.facebook.react.bridge.*
import com.facebook.react.modules.core.DeviceEventManagerModule
import kotlinx.coroutines.*
import java.io.IOException
import java.io.InputStream

@SuppressLint("MissingPermission")
class PosPrinterModule(reactContext: ReactApplicationContext) : ReactContextBaseJavaModule(reactContext) {

    companion object {
        private const val TAG = "PosPrinterModule"
    }

    private val bluetoothAdapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
    private val moduleScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var activeConnection: PrinterConnection? = null
    private var isScanning = false

    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action
            if (BluetoothDevice.ACTION_FOUND == action) {
                val device: BluetoothDevice? = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                if (device != null) {
                    val map = Arguments.createMap().apply {
                        putString("name", device.name ?: "Unknown Device")
                        putString("address", device.address)
                    }
                    sendEvent("onDeviceFound", map)
                    Log.d(TAG, "Device found: ${device.name} - ${device.address}")
                }
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED == action) {
                isScanning = false
                sendEvent("onScanFinished", null)
                Log.d(TAG, "Bluetooth discovery finished.")
            }
        }
    }

    override fun getName(): String {
        return "PosPrinterModule"
    }

    private fun sendEvent(eventName: String, params: WritableMap?) {
        reactApplicationContext
            .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter::class.java)
            .emit(eventName, params)
    }

    @ReactMethod
    fun startScan(promise: Promise) {
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            promise.reject("BLUETOOTH_DISABLED", "Bluetooth is disabled or not supported.")
            return
        }

        if (isScanning) {
            promise.resolve(true)
            return
        }

        try {
            isScanning = true
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            reactApplicationContext.registerReceiver(scanReceiver, filter)
            bluetoothAdapter.startDiscovery()
            promise.resolve(true)
        } catch (e: Exception) {
            isScanning = false
            promise.reject("SCAN_ERROR", e.message, e)
        }
    }

    @ReactMethod
    fun stopScan(promise: Promise) {
        if (!isScanning) {
            promise.resolve(true)
            return
        }

        try {
            bluetoothAdapter?.cancelDiscovery()
            isScanning = false
            reactApplicationContext.unregisterReceiver(scanReceiver)
            promise.resolve(true)
        } catch (e: Exception) {
            promise.reject("STOP_SCAN_ERROR", e.message, e)
        }
    }

    @ReactMethod
    fun connect(address: String, promise: Promise) {
        if (bluetoothAdapter == null) {
            promise.reject("BLUETOOTH_UNAVAILABLE", "Bluetooth adapter is null.")
            return
        }

        moduleScope.launch {
            try {
                val device = bluetoothAdapter.getRemoteDevice(address)
                val connection = PrinterConnection(device)
                
                val connected = connection.connect()
                if (connected) {
                    activeConnection = connection
                    promise.resolve(true)
                } else {
                    activeConnection = null
                    promise.resolve(false)
                }
            } catch (e: Exception) {
                promise.reject("CONNECT_FAILED", e.message, e)
            }
        }
    }

    @ReactMethod
    fun disconnect(promise: Promise) {
        try {
            activeConnection?.close()
            activeConnection = null
            promise.resolve(true)
        } catch (e: Exception) {
            promise.reject("DISCONNECT_FAILED", e.message, e)
        }
    }

    @ReactMethod
    fun printText(text: String, alignment: Int, promise: Promise) {
        val connection = activeConnection
        if (connection == null || !connection.isConnected) {
            promise.reject("PRINTER_NOT_CONNECTED", "Printer is not connected.")
            return
        }

        moduleScope.launch {
            val bytes = PrintProcessor.processText(text, alignment)
            val success = connection.write(bytes)
            if (success) {
                connection.write(PrintProcessor.PAPER_CUT)
                promise.resolve(true)
            } else {
                promise.reject("PRINT_FAILED", "Failed to print text.")
            }
        }
    }

    @ReactMethod
    fun printImage(uriString: String, promise: Promise) {
        val connection = activeConnection
        if (connection == null || !connection.isConnected) {
            promise.reject("PRINTER_NOT_CONNECTED", "Printer is not connected.")
            return
        }

        moduleScope.launch {
            try {
                val uri = Uri.parse(uriString)
                val inputStream: InputStream? = reactApplicationContext.contentResolver.openInputStream(uri)
                if (inputStream == null) {
                    promise.reject("IMAGE_LOAD_FAILED", "Could not open image stream.")
                    return@launch
                }
                
                val bitmap = BitmapFactory.decodeStream(inputStream)
                inputStream.close()
                
                if (bitmap == null) {
                    promise.reject("IMAGE_DECODE_FAILED", "Could not decode bitmap from stream.")
                    return@launch
                }

                val bytes = PrintProcessor.processImage(bitmap)
                bitmap.recycle()
                
                val success = connection.write(bytes)
                if (success) {
                    connection.write(PrintProcessor.PAPER_CUT)
                    promise.resolve(true)
                } else {
                    promise.reject("PRINT_FAILED", "Failed to print image.")
                }
            } catch (e: Exception) {
                promise.reject("PRINT_ERROR", e.message, e)
            }
        }
    }

    @ReactMethod
    fun printPdf(uriString: String, promise: Promise) {
        val connection = activeConnection
        if (connection == null || !connection.isConnected) {
            promise.reject("PRINTER_NOT_CONNECTED", "Printer is not connected.")
            return
        }

        moduleScope.launch {
            try {
                val uri = Uri.parse(uriString)
                val success = PdfPrintHelper.printPdf(reactApplicationContext, uri, 384, connection) { page, total ->
                    Log.d(TAG, "Printing PDF page $page of $total")
                }
                
                if (success) {
                    promise.resolve(true)
                } else {
                    promise.reject("PRINT_FAILED", "Failed to print PDF document.")
                }
            } catch (e: Exception) {
                promise.reject("PRINT_ERROR", e.message, e)
            }
        }
    }

    override fun invalidate() {
        super.invalidate()
        moduleScope.cancel()
        activeConnection?.close()
        activeConnection = null
    }
}
