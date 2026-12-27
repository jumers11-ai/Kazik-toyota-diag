package com.kazik.toyotadiag.elm

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * A raw byte-stream connection to an ELM327 adapter, regardless of whether it sits
 * behind a Bluetooth SPP socket or a Wi-Fi TCP socket. [Elm327Manager] only talks to
 * this interface, so adding USB-serial support later is a matter of one more
 * implementation.
 */
interface Elm327Transport {
    val name: String
    @Throws(IOException::class)
    fun open()
    fun inputStream(): InputStream
    fun outputStream(): OutputStream
    fun close()
    val isOpen: Boolean
}
