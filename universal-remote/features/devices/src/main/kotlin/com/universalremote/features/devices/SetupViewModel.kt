package com.universalremote.features.devices

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.universalremote.core.database.catalog.BrandRow
import com.universalremote.core.database.catalog.CatalogCommand
import com.universalremote.core.database.catalog.CatalogProfile
import com.universalremote.core.database.catalog.CatalogRepository
import com.universalremote.core.database.catalog.CategoryRow
import com.universalremote.core.database.user.DeviceRepository
import com.universalremote.core.database.user.IrBridge
import com.universalremote.core.database.user.NewButton
import com.universalremote.core.database.user.NewDevice
import com.universalremote.core.database.user.NewProfile
import com.universalremote.core.database.user.NetworkTv
import com.universalremote.core.hardware.AndroidTvDiscovery
import com.universalremote.core.hardware.BuiltInIrTransmitter
import com.universalremote.core.hardware.ControllerFactory
import com.universalremote.core.hardware.FoundTv
import com.universalremote.core.hardware.HomeNetwork
import com.universalremote.core.hardware.NetworkCheck
import com.universalremote.core.hardware.NetworkReport
import com.universalremote.core.hardware.TvIdentityStore
import com.universalremote.core.hardware.TvSearch
import com.universalremote.core.model.CommandResult
import com.universalremote.core.model.ConnectionType
import com.universalremote.core.model.DeviceCategory
import com.universalremote.core.model.KeyNames
import com.universalremote.core.model.RemoteKey
import com.universalremote.core.model.VerificationStatus
import com.universalremote.protocols.androidtv.ANDROID_TV_KEYS
import com.universalremote.protocols.androidtv.AndroidTvConnection
import com.universalremote.protocols.androidtv.AndroidTvPairing
import com.universalremote.protocols.androidtv.TvException
import com.universalremote.protocols.androidtv.TvInfo
import com.universalremote.protocols.ir.FlipperIrFile
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SetupStep { CATEGORY, BRAND, CONNECTION, TEST, TV, NAME }

/** A way to reach a device that exists right now. */
data class Transmitter(val connection: ConnectionType, val bridge: IrBridge?) {
    val name: String get() = bridge?.name ?: connection.displayName
}

/** Progress of pairing an Android TV. */
data class TvSetup(
    val search: TvSearch = TvSearch(),
    val searching: Boolean = false,
    val checking: Boolean = false,
    val report: NetworkReport? = null,
    val busy: Boolean = false,
    /** The TV is showing a code. */
    val codeNeeded: Boolean = false,
    val error: String? = null,
)

data class SetupState(
    val step: SetupStep = SetupStep.CATEGORY,
    /** Set when finding new codes for a saved device instead of adding one. */
    val existingDeviceName: String? = null,
    val categories: List<CategoryRow> = emptyList(),
    val category: DeviceCategory? = null,
    val brands: List<BrandRow> = emptyList(),
    /** Blank means "not in the list". */
    val brandName: String = "",
    val transmitters: List<Transmitter> = emptyList(),
    val transmitter: Transmitter? = null,
    val finder: CodeFinder? = null,
    /** Only one brand's codes are being tried, so the others are still worth a try. */
    val otherBrandsLeft: Boolean = false,
    val sending: Boolean = false,
    /** The current test button has been sent at least once, so the user can judge it. */
    val sent: Boolean = false,
    val error: String? = null,
    val tv: TvSetup = TvSetup(),
    val chosen: NewProfile? = null,
    val confirmedByUser: Boolean = false,
    val rooms: List<String> = emptyList(),
) {
    /** Android TVs, boxes and projectors all speak the same Wi-Fi protocol. */
    val canUseWifi: Boolean get() = existingDeviceName == null && category in ANDROID_TV_CATEGORIES

    /** Every way to reach the device, including the ones that don't need infrared. */
    val connections: List<Transmitter> get() = if (canUseWifi) listOf(ANDROID_TV) + transmitters else transmitters

    companion object {
        val ANDROID_TV = Transmitter(ConnectionType.ANDROID_TV, null)
        private val ANDROID_TV_CATEGORIES =
            setOf(DeviceCategory.TV, DeviceCategory.STREAMING_BOX, DeviceCategory.SET_TOP_BOX, DeviceCategory.PROJECTOR)
    }
}

@HiltViewModel
class SetupViewModel @Inject constructor(
    savedState: SavedStateHandle,
    @param:ApplicationContext private val context: Context,
    private val catalog: CatalogRepository,
    private val devices: DeviceRepository,
    private val builtIn: BuiltInIrTransmitter,
    private val controllers: ControllerFactory,
    private val discovery: AndroidTvDiscovery,
    private val identities: TvIdentityStore,
    private val network: HomeNetwork,
    private val networkCheck: NetworkCheck,
) : ViewModel() {
    private val existingDeviceId: Long? = savedState.get<Long>(DEVICE_ID)?.takeIf { it > 0 }
    private var firstStep: SetupStep

    private val _state: MutableStateFlow<SetupState>
    val state: StateFlow<SetupState> get() = _state.asStateFlow()

    private val _done = Channel<Long>(Channel.BUFFERED)

    /** Emits the device id once setup is complete. */
    val done = _done.receiveAsFlow()

    /** Profiles offered for testing: a brand's, or the whole category's, or an imported file. */
    private var profiles: List<CatalogProfile> = emptyList()

    /** The chosen remote's model, kept only when it says something about the user's own device. */
    private var model = ""

    private var stepBeforeTv = SetupStep.CONNECTION
    private var tvWork: Job? = null
    private var tvSearch: Job? = null
    private var chosenTv: FoundTv? = null
    private var pairing: AndroidTvPairing? = null
    private var pairedTv: NetworkTv? = null

    init {
        val category = savedState.get<String>(CATEGORY)?.let { name -> DeviceCategory.entries.firstOrNull { it.name == name } }
        val brandId = savedState.get<Int>(BRAND_ID)?.takeIf { it > 0 }
        firstStep = when {
            category != null && brandId != null -> SetupStep.CONNECTION
            category != null || existingDeviceId != null -> SetupStep.BRAND
            else -> SetupStep.CATEGORY
        }
        _state = MutableStateFlow(SetupState(step = firstStep, category = category))

        viewModelScope.launch {
            val device = existingDeviceId?.let { devices.device(it).first() }
            _state.update {
                it.copy(
                    existingDeviceName = device?.summary?.name,
                    category = device?.summary?.category ?: category,
                    categories = catalog.categories(),
                )
            }
            if (device?.summary?.connection == ConnectionType.ANDROID_TV) {
                firstStep = SetupStep.TV
                openTvStep()
                return@launch
            }
            val resolved = _state.value.category ?: return@launch
            loadBrands(resolved)
            if (brandId != null) _state.value.brands.firstOrNull { it.id == brandId }?.let { selectBrand(it) }
        }
        viewModelScope.launch {
            devices.bridges.collect { bridges ->
                val available = buildList {
                    if (builtIn.isAvailable) add(Transmitter(ConnectionType.BUILT_IN_IR, null))
                    addAll(bridges.map { Transmitter(ConnectionType.TASMOTA_IR_BRIDGE, it) })
                }
                _state.update { s ->
                    s.copy(transmitters = available, transmitter = s.transmitter?.takeIf { it in available || it == SetupState.ANDROID_TV } ?: available.firstOrNull())
                }
            }
        }
        viewModelScope.launch {
            val rooms = devices.devices.first().map { it.room }.filter { it.isNotBlank() }
            _state.update { it.copy(rooms = (rooms + DEFAULT_ROOMS).distinct()) }
        }
    }

    private suspend fun loadBrands(category: DeviceCategory) {
        val brands = catalog.brands(category)
        _state.update { it.copy(brands = brands) }
    }

    fun selectCategory(category: DeviceCategory) {
        _state.update { it.copy(category = category, brands = emptyList(), step = SetupStep.BRAND, transmitter = it.transmitters.firstOrNull()) }
        viewModelScope.launch { loadBrands(category) }
    }

    fun selectBrand(brand: BrandRow) = loadProfiles(brand.name, brand.id)

    /** For brands without codes of their own. Many share hardware with a listed brand, so every code is worth a try. */
    fun searchAllBrands(typedName: String) = loadProfiles(typedName.trim(), null)

    private fun loadProfiles(brandName: String, brandId: Int?) {
        val category = _state.value.category ?: return
        viewModelScope.launch {
            profiles = catalog.profiles(category, brandId)
            _state.update { it.copy(brandName = brandName, otherBrandsLeft = brandId != null, step = SetupStep.CONNECTION, error = null) }
        }
    }

    /** Uses an `.ir` file the user picked instead of the catalog. */
    fun importFile(uri: Uri) {
        val category = _state.value.category ?: return
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { readIrFile(uri, category) } }
            outcome.onSuccess { profile ->
                profiles = listOf(profile)
                _state.update { it.copy(brandName = "", otherBrandsLeft = true, step = SetupStep.CONNECTION, error = null) }
            }.onFailure { e ->
                _state.update { it.copy(error = e.message ?: "The file couldn't be read") }
            }
        }
    }

    private fun readIrFile(uri: Uri, category: DeviceCategory): CatalogProfile {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readNBytesCompat(MAX_FILE_BYTES + 1) }
            ?: throw IOException("The file couldn't be opened")
        if (bytes.size > MAX_FILE_BYTES) throw IOException("This file is too large to be a remote")
        val parsed = FlipperIrFile.parse(bytes.decodeToString())
        if (parsed.buttons.isEmpty()) throw IOException("The file has no buttons this app can send")
        val fileName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }.orEmpty().removeSuffix(".ir").replace('_', ' ')

        val used = mutableSetOf<RemoteKey>()
        return CatalogProfile(
            id = -1, brand = "", model = fileName, status = VerificationStatus.UNTESTED, source = IMPORT_ORIGIN,
            commands = parsed.buttons.mapIndexed { i, b ->
                val key = KeyNames.toKey(b.name, category)?.takeIf { used.add(it) }
                CatalogCommand(key, key?.label ?: KeyNames.toLabel(b.name), signalId = -1 - i, b.signal)
            },
        )
    }

    fun selectTransmitter(transmitter: Transmitter) = _state.update { it.copy(transmitter = transmitter) }

    fun startTesting() {
        if (_state.value.transmitter == SetupState.ANDROID_TV) {
            openTvStep()
        } else {
            _state.update { it.copy(step = SetupStep.TEST, finder = CodeFinder.of(profiles), sent = false, error = null) }
        }
    }

    /** Goes to Wi-Fi pairing, whatever the brand. */
    fun openTvStep() {
        _state.value.step.takeIf { it != SetupStep.TV }?.let { stepBeforeTv = it }
        _state.update { it.copy(step = SetupStep.TV, transmitter = SetupState.ANDROID_TV, tv = TvSetup(), error = null) }
        searchForTvs()
    }

    private fun searchForTvs() {
        tvSearch?.cancel()
        tvSearch = viewModelScope.launch {
            discovery.search().collect { search -> updateTv { it.copy(search = search, searching = true) } }
        }
    }

    /** Finds out what is on the network, to explain why the TV isn't in the list. */
    fun checkNetwork(typedHost: String?) {
        if (_state.value.tv.checking) return
        tvSearch?.cancel()
        updateTv { it.copy(checking = true, report = null, error = null) }
        tvSearch = viewModelScope.launch {
            val report = networkCheck.run(typedHost)
            updateTv { it.copy(checking = false, report = report) }
            searchForTvs()
        }
    }

    private fun leaveTvStep() {
        tvSearch?.cancel()
        cancelPairing()
    }

    /** Asks the TV to show its code. */
    fun pairWith(tv: FoundTv) = tvWork {
        pairing?.close()
        chosenTv = tv
        pairing = AndroidTvPairing.start(tv.host, identities.get(), PHONE_NAME, sockets = network.socketFactory())
        updateTv { it.copy(codeNeeded = true) }
    }

    fun submitCode(code: String) = tvWork {
        val tv = chosenTv ?: return@tvWork
        val session = pairing ?: return@tvWork
        try {
            session.finish(code)
        } catch (e: TvException.PairingFailed) {
            updateTv { it.copy(codeNeeded = false) }
            throw e
        }
        // Connecting right away proves that the pairing works before anything is saved.
        val connection = connectAfterPairing(tv)
        connection.close()
        finishTv(NetworkTv(tv.host, tv.name, connection.fingerprint), connection.info)
    }

    private suspend fun connectAfterPairing(tv: FoundTv): AndroidTvConnection = try {
        connect(tv)
    } catch (_: TvException) {
        delay(TV_SETTLE_MS) // Some TVs need a moment to store the pairing.
        connect(tv)
    }

    private suspend fun connect(tv: FoundTv) = AndroidTvConnection.open(
        tv.host, identities.get(), expectedFingerprint = null, sockets = network.socketFactory(),
    )

    private suspend fun finishTv(tv: NetworkTv, info: TvInfo) {
        tvSearch?.cancel()
        if (existingDeviceId != null) {
            devices.updateTv(existingDeviceId, tv)
            _done.send(existingDeviceId)
            return
        }
        pairedTv = tv
        model = info.model
        val profile = NewProfile(
            name = "Android TV",
            origin = "Android TV protocol",
            status = VerificationStatus.UNTESTED,
            buttons = ANDROID_TV_KEYS.map { (key, command) -> NewButton(key, key.label, command) },
        )
        _state.update {
            it.copy(step = SetupStep.NAME, brandName = it.brandName.ifEmpty { info.vendor }, chosen = profile, tv = TvSetup())
        }
    }

    /** Returns from entering the code to the list of TVs. */
    fun cancelPairing() {
        tvWork?.cancel()
        pairing?.close()
        pairing = null
        updateTv { it.copy(codeNeeded = false, busy = false, error = null) }
    }

    private fun tvWork(block: suspend () -> Unit) {
        if (tvWork?.isActive == true) return
        updateTv { it.copy(busy = true, error = null) }
        tvWork = viewModelScope.launch {
            try {
                block()
                updateTv { it.copy(busy = false) }
            } catch (e: TvException) {
                updateTv { it.copy(busy = false, error = e.message) }
            }
        }
    }

    private fun updateTv(change: (TvSetup) -> TvSetup) = _state.update { it.copy(tv = change(it.tv)) }

    override fun onCleared() {
        pairing?.close()
    }

    fun chooseModel(profileId: Int) = _state.update {
        it.copy(finder = it.finder?.startWith(profileId), sent = false, error = null)
    }

    fun sendTest() {
        val current = _state.value
        val command = current.finder?.nextTest ?: return
        val transmitter = current.transmitter ?: return
        if (current.sending) return
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            val result = controllers.create(transmitter.connection, transmitter.bridge, tv = null).press(command.signal)
            _state.update {
                it.copy(
                    sending = false,
                    sent = it.sent || result !is CommandResult.Failed,
                    error = (result as? CommandResult.Failed)?.error?.message,
                )
            }
        }
    }

    fun answer(worked: Boolean) {
        val finder = _state.value.finder?.answer(worked) ?: return
        _state.update { it.copy(finder = finder, sent = false, error = null) }
        if (finder.isFound) accept(finder.candidate!!, confirmed = true)
    }

    /** Continues with the codes of every other brand when the chosen brand's didn't work. */
    fun tryOtherBrands() {
        val category = _state.value.category ?: return
        val tried = profiles.map { it.id }.toSet()
        viewModelScope.launch {
            profiles = catalog.profiles(category, null).filter { it.id !in tried }
            _state.update { it.copy(finder = CodeFinder.of(profiles), otherBrandsLeft = false, sent = false, error = null) }
        }
    }

    fun restartSearch() = _state.update { it.copy(finder = it.finder?.restart(), sent = false) }

    /** Keeps the best remote found even though not every test passed. It stays marked as untested. */
    fun acceptPartialMatch() {
        _state.value.finder?.partialMatch?.let { accept(it, confirmed = false) }
    }

    /** Saves the current candidate without finishing the tests. */
    fun skipTests() {
        _state.value.finder?.candidate?.let { accept(it, confirmed = false) }
    }

    private fun accept(profile: CatalogProfile, confirmed: Boolean) {
        // When searching every brand, the matching remote's model says nothing about the user's device.
        model = if (profile.brand == _state.value.brandName) profile.model else ""
        val chosen = newProfile(profile, confirmed)
        _state.update { it.copy(chosen = chosen, confirmedByUser = confirmed) }
        val deviceId = existingDeviceId
        if (deviceId == null) {
            _state.update { it.copy(step = SetupStep.NAME) }
        } else {
            viewModelScope.launch {
                devices.addProfile(deviceId, chosen)
                _state.value.transmitter?.let { devices.updateConnection(deviceId, it.connection, it.bridge?.id) }
                _done.send(deviceId)
            }
        }
    }

    fun save(name: String, room: String) {
        val current = _state.value
        val profile = current.chosen ?: return
        val transmitter = current.transmitter ?: return
        viewModelScope.launch {
            val id = devices.create(
                NewDevice(
                    name = name,
                    category = checkNotNull(current.category),
                    brand = current.brandName,
                    model = model,
                    room = room,
                    connection = transmitter.connection,
                    bridgeId = transmitter.bridge?.id,
                    tv = pairedTv.takeIf { transmitter.connection == ConnectionType.ANDROID_TV },
                    profile = profile,
                ),
            )
            _done.send(id)
        }
    }

    private fun newProfile(profile: CatalogProfile, confirmed: Boolean) = NewProfile(
        name = listOf(profile.brand, profile.model).filter { it.isNotBlank() }.joinToString(" ").ifEmpty { "Remote" },
        origin = profile.source,
        status = if (confirmed) VerificationStatus.USER_VERIFIED else profile.status,
        buttons = profile.commands.map { NewButton(it.key, it.label, it.signal) },
    )

    /** Returns false when there is no earlier step and the screen should close. */
    fun back(): Boolean {
        val step = _state.value.step
        if (step == SetupStep.TV && _state.value.tv.codeNeeded) {
            cancelPairing()
            return true
        }
        if (step == firstStep) return false
        val previous = when (step) {
            SetupStep.TV -> stepBeforeTv.also { leaveTvStep() }
            SetupStep.NAME -> if (_state.value.transmitter == SetupState.ANDROID_TV) {
                openTvStep()
                return true
            } else {
                SetupStep.TEST
            }
            else -> SetupStep.entries[step.ordinal - 1]
        }
        _state.update { it.copy(step = previous, error = null) }
        return true
    }

    companion object {
        const val CATEGORY = "category"
        const val BRAND_ID = "brandId"
        const val DEVICE_ID = "deviceId"
        private const val PHONE_NAME = "Universal Remote"
        private const val TV_SETTLE_MS = 1_500L
        const val IMPORT_ORIGIN = "Imported file"
        private const val MAX_FILE_BYTES = 1024 * 1024
        private val DEFAULT_ROOMS = listOf("Living room", "Bedroom", "Kitchen", "Office")
    }
}

/** InputStream.readNBytes needs API 33. */
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}
