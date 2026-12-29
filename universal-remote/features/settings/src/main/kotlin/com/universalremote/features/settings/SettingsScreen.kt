package com.universalremote.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.universalremote.core.database.AppSettings
import com.universalremote.core.database.SettingsRepository
import com.universalremote.core.database.catalog.CatalogRepository
import com.universalremote.core.database.catalog.SourceEntity
import com.universalremote.core.model.ThemeMode
import com.universalremote.core.ui.AppTopBar
import com.universalremote.core.ui.InfoRow
import com.universalremote.core.ui.SectionTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsState(val settings: AppSettings = AppSettings(), val sources: List<SourceEntity> = emptyList())

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    catalog: CatalogRepository,
) : ViewModel() {
    val state = combine(repository.settings, flow { emit(catalog.sources()) }, ::SettingsState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState())

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { repository.setTheme(mode) }
    }

    fun setVibrate(enabled: Boolean) {
        viewModelScope.launch { repository.setVibrate(enabled) }
    }
}

@Composable
fun SettingsRoute(onBack: () -> Unit, onConnections: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsScreen(state, onBack, onConnections, viewModel::setTheme, viewModel::setVibrate)
}

@Composable
fun SettingsScreen(
    state: SettingsState,
    onBack: () -> Unit,
    onConnections: () -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onVibrate: (Boolean) -> Unit,
) {
    var openLicense by rememberSaveable { mutableStateOf<String?>(null) }
    Scaffold(topBar = { AppTopBar("Settings", onBack = onBack) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()), Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionTitle("Appearance")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { i, mode ->
                        SegmentedButton(
                            selected = mode == state.settings.theme,
                            onClick = { onTheme(mode) },
                            shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                            icon = {},
                        ) { Text(mode.displayName, maxLines = 1) }
                    }
                }
                InfoRow(
                    title = "Vibrate on key press",
                    icon = Icons.Rounded.Vibration,
                    onClick = { onVibrate(!state.settings.vibrate) },
                    trailing = { Switch(checked = state.settings.vibrate, onCheckedChange = null) },
                )
                InfoRow(
                    title = "Connections",
                    subtitle = "IR blaster and Wi-Fi IR bridges",
                    icon = Icons.Rounded.Sensors,
                    onClick = onConnections,
                )

                SectionTitle("Privacy", Modifier.padding(top = 16.dp))
                InfoRow(
                    title = "Everything stays on this phone",
                    subtitle = "No account, ads, analytics or servers. The app only opens connections to addresses on your home network.",
                    icon = Icons.Rounded.Lock,
                )

                SectionTitle("Where the codes come from", Modifier.padding(top = 16.dp))
                Text(
                    "Remote codes were collected by these open projects. None of them have been tested by this app's makers.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.sources.forEach { source ->
                    LicensedRow(source.name, source.license, "${source.notice}\n${source.url}") { openLicense = it }
                }

                SectionTitle("Built with", Modifier.padding(top = 16.dp))
                LicensedRow("AndroidX, Kotlin and Hilt", "Apache-2.0", "By Google, JetBrains and contributors") { openLicense = it }
            }
        }
    }
    openLicense?.let { LicenseDialog(it) { openLicense = null } }
}

/** Opens the license text for the licenses that require it to be included. */
@Composable
private fun LicensedRow(name: String, license: String, detail: String, onOpen: (String) -> Unit) = InfoRow(
    title = "$name ($license)",
    subtitle = detail,
    onClick = if (license in BUNDLED_LICENSES) ({ onOpen(license) }) else null,
)

@Composable
private fun LicenseDialog(license: String, onDismiss: () -> Unit) {
    val assets = LocalContext.current.assets
    val text = remember(license) { assets.open("licenses/$license.txt").bufferedReader().use { it.readText() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(license) },
        text = { Text(text, Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

private val BUNDLED_LICENSES = setOf("MIT", "Apache-2.0")
