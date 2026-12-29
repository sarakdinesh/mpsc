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
import com.universalremote.core.hardware.BuiltInIrTransmitter
import com.universalremote.core.hardware.ControllerFactory
import com.universalremote.core.model.CommandResult
import com.universalremote.core.model.ConnectionType
import com.universalremote.core.model.DeviceCategory
import com.universalremote.core.model.KeyNames
import com.universalremote.core.model.RemoteKey
import com.universalremote.core.model.VerificationStatus
import com.universalremote.protocols.ir.FlipperIrFile
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SetupStep { CATEGORY, BRAND, CONNECTION, TEST, NAME }

/** A way to send IR that exists right now. */
data class Transmitter(val connection: ConnectionType, val bridge: IrBridge?) {
    val name: String get() = bridge?.name ?: connection.displayName
}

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
    val sending: Boolean = false,
    /** The current test button has been sent at least once, so the user can judge it. */
    val sent: Boolean = false,
    val error: String? = null,
    val chosen: CatalogProfile? = null,
    val confirmedByUser: Boolean = false,
    val rooms: List<String> = emptyList(),
)

@HiltViewModel
class SetupViewModel @Inject constructor(
    savedState: SavedStateHandle,
    @param:ApplicationContext private val context: Context,
    private val catalog: CatalogRepository,
    private val devices: DeviceRepository,
    private val builtIn: BuiltInIrTransmitter,
    private val controllers: ControllerFactory,
) : ViewModel() {
    private val existingDeviceId: Long? = savedState.get<Long>(DEVICE_ID)?.takeIf { it > 0 }
    private val firstStep: SetupStep

    private val _state: MutableStateFlow<SetupState>
    val state: StateFlow<SetupState> get() = _state.asStateFlow()

    private val _done = Channel<Long>(Channel.BUFFERED)

    /** Emits the device id once setup is complete. */
    val done = _done.receiveAsFlow()

    /** Profiles offered for testing: a brand's, or the whole category's, or an imported file. */
    private var profiles: List<CatalogProfile> = emptyList()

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
                    s.copy(transmitters = available, transmitter = s.transmitter?.takeIf { it in available } ?: available.firstOrNull())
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
        _state.update { it.copy(category = category, brands = emptyList(), step = SetupStep.BRAND) }
        viewModelScope.launch { loadBrands(category) }
    }

    fun selectBrand(brand: BrandRow) = loadProfiles(brand.name, brand.id)

    /** For brands without codes of their own. Many share hardware with a listed brand, so every code is worth a try. */
    fun searchAllBrands(typedName: String) = loadProfiles(typedName.trim(), null)

    private fun loadProfiles(brandName: String, brandId: Int?) {
        val category = _state.value.category ?: return
        viewModelScope.launch {
            profiles = catalog.profiles(category, brandId)
            _state.update { it.copy(brandName = brandName, step = SetupStep.CONNECTION, error = null) }
        }
    }

    /** Uses an `.ir` file the user picked instead of the catalog. */
    fun importFile(uri: Uri) {
        val category = _state.value.category ?: return
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { readIrFile(uri, category) } }
            outcome.onSuccess { profile ->
                profiles = listOf(profile)
                _state.update { it.copy(brandName = "", step = SetupStep.CONNECTION, error = null) }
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

    fun startTesting() = _state.update {
        it.copy(step = SetupStep.TEST, finder = CodeFinder.of(profiles), sent = false, error = null)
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
            val result = controllers.create(transmitter.connection, transmitter.bridge).press(command.signal)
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
        _state.update { it.copy(chosen = profile, confirmedByUser = confirmed) }
        val deviceId = existingDeviceId
        if (deviceId == null) {
            _state.update { it.copy(step = SetupStep.NAME) }
        } else {
            viewModelScope.launch {
                devices.addProfile(deviceId, newProfile(profile, confirmed))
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
                    // When searching every brand, the matching remote's model says nothing about the user's device.
                    model = if (profile.brand == current.brandName) profile.model else "",
                    room = room,
                    connection = transmitter.connection,
                    bridgeId = transmitter.bridge?.id,
                    profile = newProfile(profile, current.confirmedByUser),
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
        if (step == firstStep) return false
        _state.update { it.copy(step = SetupStep.entries[step.ordinal - 1], error = null) }
        return true
    }

    companion object {
        const val CATEGORY = "category"
        const val BRAND_ID = "brandId"
        const val DEVICE_ID = "deviceId"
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
