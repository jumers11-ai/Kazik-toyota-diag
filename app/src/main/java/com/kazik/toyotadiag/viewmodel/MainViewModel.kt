package com.kazik.toyotadiag.viewmodel

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kazik.toyotadiag.ToyotaDiagApp
import com.kazik.toyotadiag.catalog.CatalogVehicle
import com.kazik.toyotadiag.catalog.CustomizationItem
import com.kazik.toyotadiag.catalog.ToyotaVehicleIndex
import com.kazik.toyotadiag.elm.ObdProtocol
import com.kazik.toyotadiag.kwp.CorollaE12ActiveTests
import com.kazik.toyotadiag.kwp.KwpActiveTest
import com.kazik.toyotadiag.kwp.KwpTestKind
import com.kazik.toyotadiag.data.entity.LiveDataSampleEntity
import com.kazik.toyotadiag.obd.DtcEntry
import com.kazik.toyotadiag.obd.LiveValue
import com.kazik.toyotadiag.obd.ObdPid
import com.kazik.toyotadiag.repository.ConnectionState
import com.kazik.toyotadiag.uds.EpsDidReference
import com.kazik.toyotadiag.uds.ToyotaEcu
import com.kazik.toyotadiag.util.CsvExporter
import com.kazik.toyotadiag.util.Prefs
import com.kazik.toyotadiag.util.ReleaseInfo
import com.kazik.toyotadiag.util.UpdateChecker
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SelectedVehicleProfile(
    val model: String,
    val generation: ToyotaVehicleIndex.Generation,
    val engine: ToyotaVehicleIndex.EngineOption,
)

data class AdaptationUiState(
    val item: CustomizationItem,
    val currentValue: String? = null,
    val verifying: Boolean = false,
    val verifyFailed: Boolean = false,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app get() = getApplication<ToyotaDiagApp>()
    private val repo get() = app.diagnosticRepository
    private val catalog get() = app.catalogRepository
    val prefs = Prefs(application)

    val connectionState: StateFlow<ConnectionState> get() = repo.connectionState
    val liveData: StateFlow<Map<Int, LiveValue>> get() = repo.liveData
    val dtcList: StateFlow<List<DtcEntry>> get() = repo.dtcList
    val catalogState get() = catalog.state
    val catalogExtracting get() = catalog.extracting

    private val _vin = MutableStateFlow<String?>(prefs.selectedVehicleVin)
    val vin: StateFlow<String?> = _vin.asStateFlow()

    private val _vehicleSearchResults = MutableStateFlow<List<CatalogVehicle>>(emptyList())
    val vehicleSearchResults: StateFlow<List<CatalogVehicle>> = _vehicleSearchResults.asStateFlow()

    private val _selectedVehicle = MutableStateFlow<CatalogVehicle?>(null)
    val selectedVehicle: StateFlow<CatalogVehicle?> = _selectedVehicle.asStateFlow()

    /** Manually-picked Model/Generation/Engine, independent of whether the catalog found a DB match. */
    private val _selectedProfile = MutableStateFlow<SelectedVehicleProfile?>(null)
    val selectedProfile: StateFlow<SelectedVehicleProfile?> = _selectedProfile.asStateFlow()

    private val _adaptations = MutableStateFlow<List<AdaptationUiState>>(emptyList())
    val adaptations: StateFlow<List<AdaptationUiState>> = _adaptations.asStateFlow()


    private val _updateAvailable = MutableStateFlow<ReleaseInfo?>(null)
    val updateAvailable: StateFlow<ReleaseInfo?> = _updateAvailable.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val klineActiveTests: List<KwpActiveTest> = CorollaE12ActiveTests

    // ───────────────────────── Module scan / per-module live data / CSV log ─────────────────────────

    val foundModules: StateFlow<List<ToyotaEcu>> get() = repo.foundModules
    val scanningModules: StateFlow<Boolean> get() = repo.scanningModules

    /** null = "Silnik (OBD)", the only module with real, decoded live-data PIDs ported so far. */
    private val _selectedModule = MutableStateFlow<ToyotaEcu?>(null)
    val selectedModule: StateFlow<ToyotaEcu?> = _selectedModule.asStateFlow()

    private val _selectedPids = MutableStateFlow(loadSelectedPids())
    val selectedPids: StateFlow<List<Int>> = _selectedPids.asStateFlow()

    private val _isLogging = MutableStateFlow(false)
    val isLogging: StateFlow<Boolean> = _isLogging.asStateFlow()

    private val _lastCsvFile = MutableStateFlow<File?>(null)
    val lastCsvFile: StateFlow<File?> = _lastCsvFile.asStateFlow()

    private var csvJob: Job? = null
    private var csvSamples = ArrayList<LiveDataSampleEntity>()

    private fun loadSelectedPids(): List<Int> {
        val csv = prefs.selectedPidsCsv
        if (csv.isBlank()) return ObdPid.CORE_FAST_PIDS.toList()
        return csv.split(",").mapNotNull { it.trim().toIntOrNull(16) }.ifEmpty { ObdPid.CORE_FAST_PIDS.toList() }
    }

    private fun saveSelectedPids(pids: List<Int>) {
        prefs.selectedPidsCsv = pids.joinToString(",") { "%02X".format(it) }
    }

    fun scanModules() {
        viewModelScope.launch {
            repo.scanModules()
        }
    }

    /** Pick which responding module to show on the Dashboard. null switches back to engine OBD data. */
    fun selectModule(ecu: ToyotaEcu?) {
        _selectedModule.value = ecu
        if (ecu == null) {
            repo.startLivePolling(_selectedPids.value.toIntArray())
        } else {
            // No decoded live-data PID table exists yet for this module (the factory
            // catalog's Data-List definitions aren't ported) — stop polling rather than
            // show numbers that would be invented.
            repo.stopLivePolling()
        }
    }

    // Known EPS DIDs (one confirmed software id — see EpsDidReference) shown as raw hex
    // only when the EPS/EMPS module is selected; this is a reference read, not polling.
    private val _epsDidValues = MutableStateFlow<Map<Int, String>>(emptyMap())
    val epsDidValues: StateFlow<Map<Int, String>> = _epsDidValues.asStateFlow()

    private val _epsReading = MutableStateFlow(false)
    val epsReading: StateFlow<Boolean> = _epsReading.asStateFlow()

    fun readEpsReference() {
        val uds = repo.udsClient ?: return
        viewModelScope.launch {
            _epsReading.value = true
            val out = LinkedHashMap<Int, String>()
            for (entry in EpsDidReference.DIDS) {
                val bytes = uds.readDid(ToyotaEcu.EPS_EMPS, entry.did)
                out[entry.did] = bytes?.joinToString(" ") { "%02X".format(it and 0xFF) } ?: "—"
            }
            _epsDidValues.value = out
            _epsReading.value = false
        }
    }

    fun togglePid(pid: Int) {
        val current = _selectedPids.value
        val next = if (pid in current) current - pid else (current + pid).sorted()
        _selectedPids.value = next
        saveSelectedPids(next)
        if (_selectedModule.value == null) repo.startLivePolling(next.toIntArray())
    }

    fun startCsvLogging() {
        if (_isLogging.value) return
        csvSamples = ArrayList()
        _isLogging.value = true
        csvJob = viewModelScope.launch {
            repo.liveData.collect { snapshot ->
                if (!_isLogging.value) return@collect
                val now = System.currentTimeMillis()
                for (pid in _selectedPids.value) {
                    val v = snapshot[pid] ?: continue
                    csvSamples.add(
                        LiveDataSampleEntity(
                            sessionId = now, timestamp = now, pid = pid,
                            label = v.label, value = v.value, unit = v.unit,
                        )
                    )
                }
            }
        }
    }

    fun stopCsvLogging() {
        _isLogging.value = false
        csvJob?.cancel()
        csvJob = null
        if (csvSamples.isNotEmpty()) {
            val file = CsvExporter.export(app, System.currentTimeMillis(), csvSamples)
            _lastCsvFile.value = file
            _statusMessage.value = "Zapisano log do pliku: ${file.name}"
        }
        csvSamples = ArrayList()
    }

    init {
        if (prefs.autoCheckUpdates) checkForUpdate()
        viewModelScope.launch { catalog.extractIfNeeded() }
    }

    fun pairedBluetoothDevices(): List<BluetoothDevice> {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return emptyList()
        return runCatching { adapter.bondedDevices.toList() }.getOrDefault(emptyList())
    }

    // ───────────────────────────── Connection ─────────────────────────────

    fun connectBluetooth(device: BluetoothDevice) {
        prefs.lastBtAddress = device.address
        repo.connectBluetooth(device, protocolFromPrefs())
    }

    fun connectWifi(host: String, port: Int) {
        prefs.lastWifiHost = host
        prefs.lastWifiPort = port
        repo.connectWifi(host, port, protocolFromPrefs())
    }

    fun connectSimulation() {
        prefs.simulationMode = true
        repo.connectSimulation()
    }

    /** Lists USB devices attached to the phone whose chip (FTDI/CH340) [UsbSerialTransport] supports. */
    fun attachedUsbDevices(): List<UsbDevice> {
        val manager = app.getSystemService(android.content.Context.USB_SERVICE) as? UsbManager
            ?: return emptyList()
        return manager.deviceList.values.filter { it.vendorId == 0x0403 || it.vendorId == 0x1A86 }
    }

    fun usbManager(): UsbManager =
        app.getSystemService(android.content.Context.USB_SERVICE) as UsbManager

    fun connectUsb(device: UsbDevice) {
        repo.connectUsb(device, protocolFromPrefs())
    }

    fun disconnect() {
        repo.stopLivePolling()
        repo.disconnect()
    }

    private fun protocolFromPrefs(): ObdProtocol =
        ObdProtocol.entries.firstOrNull { it.atCode == prefs.protocolOverride } ?: ObdProtocol.AUTO

    fun setProtocolOverride(protocol: ObdProtocol) {
        prefs.protocolOverride = protocol.atCode
    }

    // ───────────────────────────────── Live data ─────────────────────────────────

    fun startDashboardPolling() {
        if (_selectedModule.value == null) repo.startLivePolling(_selectedPids.value.toIntArray())
    }
    fun stopDashboardPolling() {
        repo.stopLivePolling()
        if (_isLogging.value) stopCsvLogging()
    }

    // ──────────────────────────────────── VIN / vehicle ────────────────────────────────────

    fun readVinFromEcu() {
        viewModelScope.launch {
            val v = repo.readVin()
            if (v != null) {
                _vin.value = v
                prefs.selectedVehicleVin = v
                _statusMessage.value = "VIN: $v"
            } else {
                _statusMessage.value = "Could not read VIN from the vehicle."
            }
        }
    }

    fun searchVehicles(query: String) {
        viewModelScope.launch {
            _vehicleSearchResults.value = catalog.searchVehicles(query)
        }
    }

    fun selectVehicle(vehicle: CatalogVehicle) {
        _selectedVehicle.value = vehicle
        prefs.selectedVehicleType = vehicle.vehicleType
        viewModelScope.launch { loadAdaptations(vehicle) }
    }

    val vehicleModels: List<String> = ToyotaVehicleIndex.MODELS
    fun generationsForModel(model: String) = ToyotaVehicleIndex.generationsFor(model)

    /**
     * Selection by Model → Generation → Engine (what someone actually knows about their
     * own car), instead of typing a free-text search string. Sets the suggested OBD
     * protocol for that chassis right away, then tries to match it to a real row in
     * `catalog.sqlite` (if downloaded) so ECU/adaptation lookups keep working; if no
     * catalog row matches yet (or the catalog isn't downloaded), the manual profile alone
     * still drives the protocol used to connect.
     */
    fun selectVehicleByModelYearEngine(
        model: String,
        generation: ToyotaVehicleIndex.Generation,
        engine: ToyotaVehicleIndex.EngineOption,
    ) {
        _selectedProfile.value = SelectedVehicleProfile(model, generation, engine)
        prefs.protocolOverride = generation.protocol.atCode
        viewModelScope.launch {
            val matches = catalog.searchVehicles(model)
            val best = matches.firstOrNull { it.name.contains(generation.generationName.substringBefore(" "), ignoreCase = true) }
                ?: matches.firstOrNull()
            if (best != null) {
                selectVehicle(best)
            } else {
                _statusMessage.value =
                    "Model ustawiony: $model ${generation.generationName}, ${engine.displayText}. " +
                        "Pobierz katalog fabryczny, aby zobaczyć adaptacje/kalibracje dla tego auta."
            }
        }
    }

    private suspend fun loadAdaptations(vehicle: CatalogVehicle) {
        val ecus = catalog.ecusForVehicle(vehicle.vehicleType)
        val items = catalog.customizationsForVehicle(ecus.map { it.categoryId })
        _adaptations.value = items.map { AdaptationUiState(it) }
    }

    // ────────────────────────────────── DTCs ──────────────────────────────────

    fun scanDtc() {
        viewModelScope.launch {
            _statusMessage.value = "Scanning ECUs…"
            repo.scanAllDtc(_vin.value)
            _statusMessage.value = null
        }
    }

    fun clearDtc() {
        viewModelScope.launch {
            val ok = repo.clearAllDtc(_vin.value)
            _statusMessage.value = if (ok) "Fault codes cleared." else "Clear failed — check connection."
        }
    }

    // ─────────────────────────────── Active tests (K-Line) ───────────────────────────────

    fun runKwpTest(test: KwpActiveTest, ecuAddress: Int, on: Boolean) {
        viewModelScope.launch {
            val kwp = repo.kwpClient ?: return@launch
            val ok = when (test.kind) {
                KwpTestKind.MASK -> kwp.ioControlMask(ecuAddress, test.testId, test.maskOrValue, on)
                KwpTestKind.BYTE -> kwp.ioControlByte(ecuAddress, test.testId, test.maskOrValue)
            }
            _statusMessage.value = if (ok) "${test.key}: ${if (on) "ON" else "OFF"}" else "${test.key}: no response"
        }
    }

    /** Modern-UDS active test equivalent: RoutineControl (service 0x31) start/stop. */
    fun runRoutine(ecu: ToyotaEcu, routineId: Int, start: Boolean) {
        viewModelScope.launch {
            val uds = repo.udsClient ?: return@launch
            val sub = if (start) 0x01 else 0x02
            val result = uds.routineControl(ecu, sub, routineId)
            _statusMessage.value = if (result != null) "Routine 0x%04X: %s".format(routineId, if (start) "started" else "stopped")
            else "Routine 0x%04X: no response".format(routineId)
        }
    }

    // ───────────────────────────── Adaptations / calibrations ─────────────────────────────

    fun readAdaptation(state: AdaptationUiState) {
        viewModelScope.launch {
            val uds = repo.udsClient ?: return@launch
            val did = state.item.writeDid ?: return@launch
            val ecu = ToyotaEcu.entries.firstOrNull { it.txId == state.item.targetCategoryId } ?: ToyotaEcu.BODY_GATEWAY
            val raw = uds.readDid(ecu, did)
            val bitText = raw?.let { extractBits(it, state.item.currentBitStart, state.item.currentBitEnd) }
            updateAdaptation(state.item.itemId) { it.copy(currentValue = bitText ?: "—") }
        }
    }

    fun writeAdaptation(state: AdaptationUiState, choice: String) {
        viewModelScope.launch {
            val uds = repo.udsClient ?: return@launch
            val did = state.item.writeDid ?: return@launch
            val ecu = ToyotaEcu.entries.firstOrNull { it.txId == state.item.targetCategoryId } ?: ToyotaEcu.BODY_GATEWAY
            updateAdaptation(state.item.itemId) { it.copy(verifying = true, verifyFailed = false) }
            val value = choice.toIntOrNull(16) ?: choice.toIntOrNull() ?: 0
            val ok = uds.writeDid(ecu, did, intArrayOf(value))
            val readBack = if (ok) uds.readDid(ecu, did) else null
            val verified = readBack != null && readBack.getOrNull(0) == value
            updateAdaptation(state.item.itemId) {
                it.copy(
                    verifying = false,
                    verifyFailed = ok && !verified,
                    currentValue = readBack?.let { b -> extractBits(b, state.item.currentBitStart, state.item.currentBitEnd) }
                )
            }
        }
    }

    private fun updateAdaptation(itemId: Int, transform: (AdaptationUiState) -> AdaptationUiState) {
        _adaptations.value = _adaptations.value.map { if (it.item.itemId == itemId) transform(it) else it }
    }

    private fun extractBits(bytes: IntArray, bitStart: Int?, bitEnd: Int?): String {
        if (bitStart == null || bitEnd == null || bytes.isEmpty()) {
            return bytes.joinToString(" ") { "%02X".format(it and 0xFF) }
        }
        val whole = bytes.fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xFF) }
        val width = bitEnd - bitStart + 1
        val shifted = (whole shr bitStart) and ((1L shl width) - 1)
        return shifted.toString(16).uppercase()
    }


    // ───────────────────────────────── Updates ─────────────────────────────────

    fun checkForUpdate() {
        viewModelScope.launch {
            _updateAvailable.value = UpdateChecker.checkForUpdate()
        }
    }

    fun dismissUpdate() {
        _updateAvailable.value = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }
}
