package com.kazik.toyotadiag.elm

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

sealed class ElmResult {
    data class Ok(val lines: List<String>) : ElmResult()
    data class Error(val message: String) : ElmResult()
}

/**
 * Low level ELM327 command/response engine. Owns the transport's streams, serializes
 * every AT/OBD command through a mutex (an ELM327 is a strictly half-duplex,
 * one-command-at-a-time device), strips the adapter's echo/prompt framing, and exposes
 * raw hex response lines upward to [com.kazik.toyotadiag.obd.ObdService] and
 * [com.kazik.toyotadiag.uds.UdsClient].
 */
class Elm327Manager(private val transport: Elm327Transport) {

    private val mutex = Mutex()
    private lateinit var input: InputStream
    private lateinit var output: OutputStream

    var protocol: ObdProtocol = ObdProtocol.AUTO
        private set
    var adapterVersion: String = ""
        private set

    @Throws(IOException::class)
    suspend fun connectAndInitialize(preferredProtocol: ObdProtocol = ObdProtocol.AUTO): ElmResult {
        if (!transport.isOpen) transport.open()
        input = transport.inputStream()
        output = transport.outputStream()

        sendRaw("\r\r") // wake up / flush any garbage
        val reset = send("ATZ", timeoutMs = 2000)
        adapterVersion = (reset as? ElmResult.Ok)?.lines?.lastOrNull().orEmpty()

        send("ATE0")           // echo off
        send("ATL0")           // linefeeds off
        send("ATS0")           // spaces off
        send("ATH1")           // headers ON (we need them for ISO-TP addressing)
        send("ATAL")           // allow long messages
        send("ATSP${preferredProtocol.atCode}")
        protocol = preferredProtocol

        val idle = send("ATDPN")
        return idle
    }

    /** Switches the active OBD/UDS protocol at runtime (used by K-Line vs CAN screens). */
    suspend fun setProtocol(p: ObdProtocol) {
        send("ATSP${p.atCode}")
        protocol = p
    }

    /** Sets the CAN/KWP transmit header, e.g. "7E0" for the Engine ECU on CAN. */
    suspend fun setHeader(header: String) {
        send("ATSH$header")
    }

    /** Toggles automatic ISO-TP flow control (ATCAF) — on for CAN, off for raw KWP byte pushes. */
    suspend fun setCanAutoFormat(enabled: Boolean) {
        send(if (enabled) "ATCAF1" else "ATCAF0")
    }

    suspend fun setCanReceiveFilter(canId: String) {
        send("ATCRA$canId")
    }

    suspend fun clearFilters() {
        send("ATCRA")
    }

    /** Sends a hex payload (no spaces needed) and returns the parsed response lines. */
    suspend fun sendHex(hexPayload: String, timeoutMs: Long = 2000): ElmResult =
        send(hexPayload.replace(" ", ""), timeoutMs)

    suspend fun send(command: String, timeoutMs: Long = 1500): ElmResult = mutex.withLock {
        return@withLock try {
            sendRaw("$command\r")
            val raw = withTimeoutOrNull(timeoutMs) { readUntilPrompt() }
                ?: return@withLock ElmResult.Error("Timeout waiting for response to $command")
            parseResponse(raw)
        } catch (e: IOException) {
            ElmResult.Error(e.message ?: "I/O error")
        }
    }

    private fun sendRaw(s: String) {
        output.write(s.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    /** Reads bytes until the ELM327 prompt character '>' appears, per the AT command protocol. */
    private fun readUntilPrompt(): String {
        val sb = StringBuilder()
        val buf = ByteArray(256)
        while (true) {
            val n = input.read(buf)
            if (n < 0) throw IOException("Stream closed")
            for (i in 0 until n) {
                val c = buf[i].toInt().toChar()
                if (c == '>') return sb.toString()
                if (c.code != 0) sb.append(c)
            }
        }
    }

    private fun parseResponse(raw: String): ElmResult {
        val lines = raw.split("\r", "\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val joined = lines.joinToString(" ")
        for (err in ERROR_TOKENS) {
            if (joined.contains(err, ignoreCase = true)) return ElmResult.Error(err)
        }
        return ElmResult.Ok(lines)
    }

    fun disconnect() {
        transport.close()
    }

    companion object {
        private val ERROR_TOKENS = listOf(
            "NO DATA", "UNABLE TO CONNECT", "BUS INIT", "ERROR", "STOPPED",
            "CAN ERROR", "BUS BUSY", "?", "FB ERROR", "DATA ERROR"
        )
    }
}
