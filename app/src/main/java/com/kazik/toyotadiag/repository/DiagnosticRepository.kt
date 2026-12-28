package com.kazik.toyotadiag.repository

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import com.kazik.toyotadiag.catalog.CatalogRepository
import com.kazik.toyotadiag.data.AppDatabase
import com.kazik.toyotadiag.data.entity.DtcLogEntity
import com.kazik.toyotadiag.elm.BluetoothTransport
import com.kazik.toyotadiag.elm.Elm327Manager
import com.kazik.toyotadiag.elm.ElmResult
import com.kazik.toyotadiag.elm.ObdProtocol
import com.kazik.toyotadiag.elm.SimulatedTransport
import com.kazik.toyotadiag.elm.UsbSerialTransport
import com.kazik.toyotadiag.elm.WifiTransport
import com.kazik.toyotadiag.kwp.Kwp2000Client
import com.kazik.toyotadiag.obd.ActuatorStatus
import com.kazik.toyotadiag.obd.DtcEntry
import com.kazik.toyotadiag.obd.LiveValue
import com.kazik.toyotadiag.obd.ObdPid
import com.kazik.toyotadiag.obd.ObdService
import com.kazik.toyotadiag.obd.decodeActuatorStatus
import com.kazik.toyotadiag.uds.ToyotaEcu
import com.kazik.toyotadiag.uds.UdsClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class ConnectionState {
    data object Disconnected : ConnectionState()
    data object Connecting : ConnectionState()
    data class Connected(val deviceName: String, val protocol: ObdProtocol, val simulated: Boolean) : ConnectionState()
    data class Failed(val message: String) : ConnectionState()
}

/**
 * The single owner of the live ELM327 connection and every protocol client built on top
 * of it (OBD, UDS, KWP2000). ViewModels talk to this, never to the transport layer
 * directly, so the dashboard, DTC, active-test and adaptation screens all share one
 * connection instead of fighting over the adapter.
 */
class DiagnosticRepository(
    private val context: Context,
    val catalogRepository: CatalogRepository,
    private val database: AppDatabase,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var elm: Elm327Manager? = null
    var obdService: ObdService? = null
        private set
    var udsClient: UdsClient? = null
        private set
    var kwpClient: Kwp2000Client? = null
        private set

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState

    private val _liveData = MutableStateFlow<Map<Int, LiveValue>>(emptyMap())
    val liveData: StateFlow<Map<Int, LiveValue>> = _liveData

    private val _actuatorStatus = MutableStateFlow<ActuatorStatus?>(null)
    val actuatorStatus: StateFlow<ActuatorStatus?> = _actuatorStatus

    private val _dtcList = MutableStateFlow<List<DtcEntry>>(emptyList())
    val dtcList: StateFlow<List<DtcEntry>> = _dtcList

    private val _foundModules = MutableStateFlow<List<ToyotaEcu>>(emptyList())
    val foundModules: StateFlow<List<ToyotaEcu>> = _foundModules

    private val _scanningModules = MutableStateFlow(false)
    val scanningModules: StateFlow<Boolean> = _scanningModules

    private var pollingJob: Job? = null

    // ───────────────────────────── Connection lifecycle ─────────────────────────────

    fun connectSimulation() = connectWith(SimulatedTransport(), ObdProtocol.ISO_15765_11_500, simulated = true)

    fun connectBluetooth(device: BluetoothDevice, protocol: ObdProtocol = ObdProtocol.AUTO) =
        connectWith(BluetoothTransport(device), protocol, simulated = false)

    fun connectWifi(host: String, port: Int, protocol: ObdProtocol = ObdProtocol.AUTO) =
        connectWith(WifiTransport(host, port), protocol, simulated = false)

    /**
     * Connects to a "Mini VCI" / generic USB-OBD adapter over Android's USB Host API.
     * Requires [UsbManager.hasPermission] to already be granted for [device] (the caller
     * is expected to have gone through [UsbManager.requestPermission] first).
     */
    fun connectUsb(device: UsbDevice, protocol: ObdProtocol = ObdProtocol.AUTO) {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        connectWith(UsbSerialTransport(usbManager, device), protocol, simulated = false)
    }

    private fun connectWith(
        transport: com.kazik.toyotadiag.elm.Elm327Transport,
        protocol: ObdProtocol,
        simulated: Boolean,
    ) {
        _connectionState.value = ConnectionState.Connecting
        scope.launch {
            try {
                val manager = Elm327Manager(transport)
                val result = manager.connectAndInitialize(protocol)
                if (result is ElmResult.Error && !simulated) {
                    _connectionState.value = ConnectionState.Failed(result.message)
                    return@launch
                }
                elm = manager
                obdService = ObdService(manager)
                udsClient = UdsClient(manager)
                kwpClient = Kwp2000Client(manager)
                _connectionState.value = ConnectionState.Connected(transport.name, manager.protocol, simulated)
            } catch (e: Exception) {
                _connectionState.value = ConnectionState.Failed(e.message ?: "Connection failed")
            }
        }
    }

    fun disconnect() {
        stopLivePolling()
        elm?.disconnect()
        elm = null
        obdService = null
        udsClient = null
        kwpClient = null
        _connectionState.value = ConnectionState.Disconnected
        _liveData.value = emptyMap()
        _dtcList.value = emptyList()
        _foundModules.value = emptyList()
    }

    val isConnected: Boolean get() = _connectionState.value is ConnectionState.Connected
    val isSimulated: Boolean get() = (_connectionState.value as? ConnectionState.Connected)?.simulated == true

    // ───────────────────────────────── Live data ─────────────────────────────────

    fun startLivePolling(pids: IntArray = ObdPid.CORE_FAST_PIDS, intervalMs: Long = 400) {
        stopLivePolling()
        val obd = obdService ?: return
        pollingJob = scope.launch {
            while (true) {
                val snapshot = HashMap(_liveData.value)
                for (pid in pids) {
                    val readings = obd.readLiveData(pid)
                    readings.firstOrNull()?.let { (_, value) -> snapshot[pid] = value }
                }
                _liveData.value = snapshot
                obd.readLiveData(ObdPid.PID_ACTUATOR_STATUS).firstOrNull()?.let { (_, value) ->
                    _actuatorStatus.value = decodeActuatorStatus(value.raw)
                }
                delay(intervalMs)
            }
        }
    }

    fun stopLivePolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    /**
     * Scans every known Toyota CAN ECU address (engine, transmission, hybrid, meter,
     * A/C, body/gateway, ABS/VSC, EPS, SRS) with UDS TesterPresent and reports which
     * ones actually answer on this vehicle — so the Dashboard can offer live data
     * per responding module instead of guessing which ECUs exist.
     */
    suspend fun scanModules(): List<ToyotaEcu> = withContext(Dispatchers.IO) {
        _scanningModules.value = true
        try {
            val found = udsClient?.scanEcus() ?: emptyList()
            _foundModules.value = found
            found
        } finally {
            _scanningModules.value = false
        }
    }

    // ────────────────────────────────── DTCs ──────────────────────────────────

    suspend fun scanAllDtc(vin: String?): List<DtcEntry> = withContext(Dispatchers.IO) {
        val obd = obdService ?: return@withContext emptyList()
        val found = ArrayList<DtcEntry>()
        found.addAll(obd.readConfirmedDtc())
        found.addAll(obd.readPendingDtc())
        found.addAll(obd.readPermanentDtc())

        // Also sweep known UDS ECUs individually so modules that don't answer the
        // functional broadcast (body/ABS/SRS on some models) are still covered.
        udsClient?.let { uds ->
            for (ecuEntry in ToyotaEcu.entries) {
                runCatching {
                    found.addAll(uds.readDtc(ecuEntry, 0x08))
                    found.addAll(uds.readDtc(ecuEntry, 0x04))
                }
            }
        }

        val deduped = found.distinctBy { it.code to it.status to it.ecuName }
        val enriched = deduped.map { entry ->
            val info = catalogRepository.describeDtc(entry.code)
            entry.copy(
                description = info.description.ifBlank { info.comment },
                comment = info.comment
            )
        }
        _dtcList.value = enriched

        if (!vin.isNullOrBlank() && enriched.isNotEmpty()) {
            database.dtcLogDao().insertAll(
                enriched.map {
                    DtcLogEntity(
                        vin = vin, code = it.code, status = it.status.name,
                        ecuName = it.ecuName, description = it.description
                    )
                }
            )
        }
        enriched
    }

    suspend fun clearAllDtc(vin: String?): Boolean = withContext(Dispatchers.IO) {
        val obd = obdService ?: return@withContext false
        val ok = obd.clearDtc()
        udsClient?.let { uds -> for (ecuEntry in ToyotaEcu.entries) runCatching { uds.clearDtc(ecuEntry) } }
        if (ok) {
            _dtcList.value = emptyList()
            if (!vin.isNullOrBlank()) database.dtcLogDao().markAllCleared(vin)
        }
        ok
    }

    suspend fun readVin(): String? = withContext(Dispatchers.IO) {
        obdService?.readVin() ?: udsClient?.readDid(ToyotaEcu.ENGINE, 0xF190)?.let {
            it.map(Int::toChar).joinToString("").trim('\u0000', ' ')
        }
    }
}
