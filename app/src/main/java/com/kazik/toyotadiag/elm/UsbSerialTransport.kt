package com.kazik.toyotadiag.elm

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * USB-serial transport for "Mini VCI" / generic USB-OBD adapters.
 *
 * Important, honest limitation: the genuine Xhorse Mini VCI talks to Toyota's
 * official Techstream/GTS software through a proprietary binary protocol wrapped
 * by the Windows-only `MVCI32.dll` (a closed SAE-J2534 "PassThru" driver). That
 * wire protocol has never been publicly documented and is NOT reimplemented here.
 *
 * What this class DOES do: open the adapter's on-board USB-to-serial chip
 * (FTDI or CH340 - the two chips actually found inside the vast majority of
 * "VCI"/"Mini VCI"-branded dongles sold for Toyota diagnostics, including most
 * clones) as a plain serial port, the same way [BluetoothTransport] opens an SPP
 * socket. [Elm327Manager] then drives it with the normal AT-command handshake.
 * This works whenever the adapter's firmware answers ELM327-style commands on
 * that serial link - true of the great majority of USB "VCI" dongles on the
 * market - but will NOT work against a 100% genuine Xhorse unit running only its
 * original J2534 firmware, since that one never speaks ELM327 over USB at all.
 */
class UsbSerialTransport(
    private val manager: UsbManager,
    private val device: UsbDevice,
    private val baudRate: Int = 38400,
) : Elm327Transport {

    override val name: String
        get() = "Mini VCI / USB (${chipName()})"

    private var connection: UsbDeviceConnection? = null
    private var usbInterface: UsbInterface? = null
    private var epIn: UsbEndpoint? = null
    private var epOut: UsbEndpoint? = null
    private var driver: ChipDriver? = null
    private var reader: ReaderThread? = null
    override var isOpen: Boolean = false
        private set

    private val rxQueue = LinkedBlockingQueue<Int>(1 shl 16)

    private enum class Chip { FTDI, CH340, UNKNOWN }

    private fun chip(): Chip = when (device.vendorId) {
        0x0403 -> Chip.FTDI // FTDI (FT232R/FT231X/...) - used by genuine Xhorse Mini VCI boards
        0x1A86 -> Chip.CH340 // WCH CH340/CH341 - used by most cheap Mini VCI / ELM327 USB clones
        else -> Chip.UNKNOWN
    }

    private fun chipName(): String = when (chip()) {
        Chip.FTDI -> "FTDI"
        Chip.CH340 -> "CH340"
        Chip.UNKNOWN -> "VID ${"%04X".format(device.vendorId)}:${"%04X".format(device.productId)}"
    }

    @Throws(IOException::class)
    override fun open() {
        if (!manager.hasPermission(device)) {
            throw IOException("Brak uprawnień USB dla urządzenia ${device.deviceName}")
        }
        val iface = (0 until device.interfaceCount)
            .map { device.getInterface(it) }
            .firstOrNull { it.endpointCount >= 2 }
            ?: throw IOException("Urządzenie USB nie udostępnia interfejsu danych")
        usbInterface = iface

        var inEp: UsbEndpoint? = null
        var outEp: UsbEndpoint? = null
        for (i in 0 until iface.endpointCount) {
            val ep = iface.getEndpoint(i)
            if (ep.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
            if (ep.direction == UsbConstants.USB_DIR_IN) inEp = ep
            if (ep.direction == UsbConstants.USB_DIR_OUT) outEp = ep
        }
        epIn = inEp ?: throw IOException("Nie znaleziono wejściowego punktu końcowego USB")
        epOut = outEp ?: throw IOException("Nie znaleziono wyjściowego punktu końcowego USB")

        val conn = manager.openDevice(device) ?: throw IOException("Nie można otworzyć urządzenia USB")
        if (!conn.claimInterface(iface, true)) {
            conn.close()
            throw IOException("Nie można przejąć interfejsu USB (zajęty przez inny proces?)")
        }
        connection = conn

        driver = when (chip()) {
            Chip.FTDI -> FtdiDriver(conn, iface.getEndpoint(0).let { 0 }).also { it.init(baudRate) }
            Chip.CH340 -> Ch340Driver(conn).also { it.init(baudRate) }
            Chip.UNKNOWN -> throw IOException(
                "Nieobsługiwany chip USB-serial (VID=${"%04X".format(device.vendorId)}, " +
                    "PID=${"%04X".format(device.productId)}). Obsługiwane: FTDI (0403), CH340 (1A86)."
            )
        }

        isOpen = true
        val r = ReaderThread(conn, epIn!!, rxQueue)
        r.isDaemon = true
        r.start()
        reader = r
    }

    override fun inputStream(): InputStream = object : InputStream() {
        override fun read(): Int {
            if (!isOpen) return -1
            val v = rxQueue.poll(5, TimeUnit.SECONDS) ?: return -1
            return if (v < 0) -1 else v
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (!isOpen) return -1
            val first = rxQueue.poll(5, TimeUnit.SECONDS) ?: return -1
            if (first < 0) return -1
            b[off] = first.toByte()
            var n = 1
            while (n < len) {
                val next = rxQueue.poll(5, TimeUnit.MILLISECONDS) ?: break
                if (next < 0) break
                b[off + n] = next.toByte()
                n++
            }
            return n
        }
    }

    override fun outputStream(): OutputStream = object : OutputStream() {
        override fun write(b: Int) = write(byteArrayOf(b.toByte()))

        override fun write(b: ByteArray, off: Int, len: Int) {
            val conn = connection ?: throw IOException("USB niepołączone")
            val ep = epOut ?: throw IOException("USB niepołączone")
            val chunk = b.copyOfRange(off, off + len)
            val sent = conn.bulkTransfer(ep, chunk, chunk.size, 3000)
            if (sent < 0) throw IOException("Błąd zapisu USB")
        }
    }

    override fun close() {
        isOpen = false
        reader?.stopRunning()
        reader = null
        try {
            usbInterface?.let { connection?.releaseInterface(it) }
        } catch (_: Exception) {
        }
        connection?.close()
        connection = null
        rxQueue.clear()
    }

    /** Background thread that continuously drains the bulk-IN endpoint into [rxQueue]. */
    private class ReaderThread(
        private val conn: UsbDeviceConnection,
        private val epIn: UsbEndpoint,
        private val queue: LinkedBlockingQueue<Int>,
    ) : Thread("usb-vci-reader") {
        @Volatile private var running = true
        fun stopRunning() { running = false }

        override fun run() {
            val buf = ByteArray(4096)
            while (running) {
                val n = try {
                    conn.bulkTransfer(epIn, buf, buf.size, 500)
                } catch (e: Exception) {
                    -1
                }
                if (n > 0) {
                    // FTDI prepends a 2-byte modem-status header to every bulk-IN packet.
                    val start = if (epIn.maxPacketSize in 1..n && n >= 2 &&
                        (buf[0].toInt() and 0x0F) == 0x01
                    ) 2 else 0
                    for (i in start until n) queue.offer(buf[i].toInt() and 0xFF)
                }
            }
        }
    }

    private interface ChipDriver {
        fun init(baudRate: Int)
    }

    /** Minimal FTDI FT232R/FT231X control-transfer sequence (AN232B-05 divisor table). */
    private class FtdiDriver(private val conn: UsbDeviceConnection, private val ifaceIndex: Int) : ChipDriver {
        private val reqTypeOut = 0x40 // USB_TYPE_VENDOR | USB_DIR_OUT
        private val sioReset = 0
        private val sioSetBaud = 3
        private val sioSetData = 4
        private val sioSetFlowCtrl = 2

        override fun init(baudRate: Int) {
            ctrl(sioReset, 0) // full reset
            ctrl(sioSetFlowCtrl, 0) // no flow control
            ctrl(sioSetData, 0x0008) // 8N1
            ctrl(sioSetBaud, ftdiDivisor(baudRate))
        }

        private fun ctrl(request: Int, value: Int) {
            conn.controlTransfer(reqTypeOut, request, value, 0, null, 0, 1000)
        }

        private fun ftdiDivisor(baudRate: Int): Int {
            val fracCode = intArrayOf(0, 3, 2, 4, 1, 5, 6, 7)
            val base = 48_000_000
            if (baudRate <= 0) return 0
            val divisor3 = base / 2 / baudRate
            var divisor = divisor3 shr 3
            divisor = divisor or (fracCode[divisor3 and 0x7] shl 14)
            if (divisor == 1) divisor = 0 else if (divisor == 0x4001) divisor = 1
            return divisor
        }
    }

    /** Minimal CH340/CH341 vendor control sequence (widely documented reverse-engineered values). */
    private class Ch340Driver(private val conn: UsbDeviceConnection) : ChipDriver {
        private val reqTypeVendor = 0x40

        override fun init(baudRate: Int) {
            conn.controlTransfer(reqTypeVendor, 0xA1, 0, 0, null, 0, 1000) // init
            val factor = (1532620800 / baudRate).let { if (it == 0) 1 else it }
            var fct = 0
            var fv = factor
            while (fv >= 0x100 || fv == 0) { fv = fv shr 1; fct++ }
            fv += if (fv == 0) 0 else 0
            val divisor = (0x100 - fv) and 0xFF
            val value = 0x1312 or divisor
            conn.controlTransfer(reqTypeVendor, 0x9A, 0x1312, value, null, 0, 1000)
            conn.controlTransfer(reqTypeVendor, 0x9A, 0x2518, 0x0050, null, 0, 1000) // 8N1, no flow control
        }
    }
}
