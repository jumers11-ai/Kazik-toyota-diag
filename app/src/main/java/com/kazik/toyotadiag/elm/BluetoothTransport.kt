package com.kazik.toyotadiag.elm

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Classic Bluetooth SPP transport, the overwhelmingly common way cheap ELM327 dongles
 * are reached from Android. Falls back to a reflection-based "insecure" RFCOMM channel
 * when the standard [BluetoothDevice.createRfcommSocketToServiceRecord] handshake is
 * refused, which a number of clone adapters require.
 */
class BluetoothTransport(private val device: BluetoothDevice) : Elm327Transport {

    private var socket: BluetoothSocket? = null

    override val name: String
        get() = runCatching { device.name }.getOrNull() ?: device.address

    override val isOpen: Boolean
        get() = socket?.isConnected == true

    @SuppressLint("MissingPermission")
    @Throws(IOException::class)
    override fun open() {
        BluetoothAdapter.getDefaultAdapter()?.cancelDiscovery()
        var lastError: IOException? = null

        // 1) Standard secure SPP socket.
        try {
            val s = device.createRfcommSocketToServiceRecord(SPP_UUID)
            s.connect()
            socket = s
            return
        } catch (e: IOException) {
            lastError = e
        }

        // 2) Insecure socket (some ELM327 clones reject SSP/bonding).
        try {
            val s = device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
            s.connect()
            socket = s
            return
        } catch (e: IOException) {
            lastError = e
        }

        // 3) Reflection fallback: channel 1 RFCOMM, used by very old/odd clones.
        try {
            val m = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            val s = m.invoke(device, 1) as BluetoothSocket
            s.connect()
            socket = s
            return
        } catch (e: Exception) {
            throw lastError ?: IOException("Could not open RFCOMM socket to $name", e)
        }
    }

    @SuppressLint("MissingPermission")
    override fun inputStream(): InputStream = socket?.inputStream
        ?: throw IOException("Socket not open")

    override fun outputStream(): OutputStream = socket?.outputStream
        ?: throw IOException("Socket not open")

    override fun close() {
        runCatching { socket?.close() }
        socket = null
    }

    companion object {
        /** Standard Serial Port Profile UUID used by virtually every ELM327 dongle. */
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
