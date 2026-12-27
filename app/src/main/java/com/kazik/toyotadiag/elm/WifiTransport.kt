package com.kazik.toyotadiag.elm

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * TCP transport for Wi-Fi ELM327 adapters (e.g. the common ESP32/WiFi OBD dongles that
 * expose a telnet-like socket, typically on 192.168.0.10:35000).
 */
class WifiTransport(
    private val host: String = DEFAULT_HOST,
    private val port: Int = DEFAULT_PORT,
) : Elm327Transport {

    private var socket: Socket? = null

    override val name: String get() = "$host:$port"

    override val isOpen: Boolean
        get() = socket?.isConnected == true

    @Throws(IOException::class)
    override fun open() {
        val s = Socket()
        s.tcpNoDelay = true
        s.connect(InetSocketAddress(host, port), 5000)
        socket = s
    }

    override fun inputStream(): InputStream = socket?.getInputStream()
        ?: throw IOException("Socket not open")

    override fun outputStream(): OutputStream = socket?.getOutputStream()
        ?: throw IOException("Socket not open")

    override fun close() {
        runCatching { socket?.close() }
        socket = null
    }

    companion object {
        const val DEFAULT_HOST = "192.168.0.10"
        const val DEFAULT_PORT = 35000
    }
}
