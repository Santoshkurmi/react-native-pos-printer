package com.reactnativeposprinter

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream
import java.util.UUID

class PrinterConnection(private val device: BluetoothDevice) {
    companion object {
        private const val TAG = "PrinterConnection"
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
    }

    private var socket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    var isConnected = false
        private set

    @SuppressLint("MissingPermission")
    suspend fun connect(retries: Int = 3, retryDelayMs: Long = 500): Boolean = withContext(Dispatchers.IO) {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return@withContext false
        
        for (attempt in 1..retries) {
            try {
                Log.d(TAG, "Connection attempt $attempt to ${device.name} (${device.address})")
                
                // Fallback to custom UUID if the device doesn't have SPP, but try SPP first
                var uuidToUse = SPP_UUID
                val deviceUuids = device.uuids
                if (deviceUuids != null && deviceUuids.isNotEmpty()) {
                    val uuidList = deviceUuids.map { it.uuid }
                    if (!uuidList.contains(SPP_UUID)) {
                        uuidToUse = deviceUuids[0].uuid
                    }
                }

                socket = device.createRfcommSocketToServiceRecord(uuidToUse)
                adapter.cancelDiscovery() // Always cancel discovery before connecting
                
                socket?.connect()
                outputStream = socket?.outputStream
                isConnected = true
                Log.d(TAG, "Successfully connected to printer.")
                return@withContext true
            } catch (e: IOException) {
                Log.e(TAG, "Connection attempt $attempt failed: ${e.message}")
                close()
                if (attempt < retries) {
                    kotlinx.coroutines.delay(retryDelayMs)
                }
            }
        }
        return@withContext false
    }

    suspend fun write(bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        if (!isConnected || outputStream == null) {
            Log.e(TAG, "Cannot write: Printer is not connected.")
            return@withContext false
        }
        try {
            outputStream?.write(bytes)
            outputStream?.flush()
            return@withContext true
        } catch (e: IOException) {
            Log.e(TAG, "Write failed: ${e.message}")
            isConnected = false
            close()
            return@withContext false
        }
    }

    fun close() {
        isConnected = false
        try {
            outputStream?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Error closing stream: ${e.message}")
        }
        outputStream = null
        try {
            socket?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Error closing socket: ${e.message}")
        }
        socket = null
    }
}
