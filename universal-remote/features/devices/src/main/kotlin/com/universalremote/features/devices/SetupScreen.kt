package com.universalremote.features.devices

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.universalremote.core.database.catalog.BrandRow
import com.universalremote.core.hardware.FoundTv
import com.universalremote.core.model.ConnectionType
import com.universalremote.core.model.DeviceCategory
import com.universalremote.core.model.KeyGroup
import com.universalremote.core.ui.AppTopBar
import com.universalremote.core.ui.InfoRow
import com.universalremote.core.ui.icon

/** What the steps can do; implemented by [SetupViewModel]. */
class SetupActions(
    val selectCategory: (DeviceCategory) -> Unit = {},
    val selectBrand: (BrandRow) -> Unit = {},
    val searchAllBrands: (String) -> Unit = {},
    val importFile: () -> Unit = {},
    val selectTransmitter: (Transmitter) -> Unit = {},
    val openConnections: () -> Unit = {},
    val startTesting: () -> Unit = {},
    val openTvStep: () -> Unit = {},
    val pairWith: (FoundTv) -> Unit = {},
    val checkNetwork: (String?) -> Unit = {},
    val submitCode: (String) -> Unit = {},
    val chooseModel: (Int) -> Unit = {},
    val sendTest: () -> Unit = {},
    val answer: (Boolean) -> Unit = {},
    val restartSearch: () -> Unit = {},
    val tryOtherBrands: () -> Unit = {},
    val acceptPartialMatch: () -> Unit = {},
    val skipTests: () -> Unit = {},
    val save: (String, String) -> Unit = { _, _ -> },
)

@Composable
fun SetupRoute(
    onClose: () -> Unit,
    onDone: (Long) -> Unit,
    onOpenConnections: () -> Unit,
    viewModel: SetupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.done.collect(onDone) }
    // ".ir" has no registered type, so every file has to be selectable; the parser rejects the wrong ones.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(viewModel::importFile) }
    val back = { if (!viewModel.back()) onClose() }
    BackHandler(onBack = back)

    SetupScreen(
        state = state,
        onBack = back,
        actions = remember(viewModel) {
            SetupActions(
                selectCategory = viewModel::selectCategory,
                selectBrand = viewModel::selectBrand,
                searchAllBrands = viewModel::searchAllBrands,
                importFile = { picker.launch(arrayOf("*/*")) },
                selectTransmitter = viewModel::selectTransmitter,
                openConnections = onOpenConnections,
                startTesting = viewModel::startTesting,
                openTvStep = viewModel::openTvStep,
                pairWith = viewModel::pairWith,
                checkNetwork = viewModel::checkNetwork,
                submitCode = viewModel::submitCode,
                chooseModel = viewModel::chooseModel,
                sendTest = viewModel::sendTest,
                answer = viewModel::answer,
                restartSearch = viewModel::restartSearch,
                tryOtherBrands = viewModel::tryOtherBrands,
                acceptPartialMatch = viewModel::acceptPartialMatch,
                skipTests = viewModel::skipTests,
                save = viewModel::save,
            )
        },
    )
}

@Composable
fun SetupScreen(state: SetupState, actions: SetupActions, onBack: () -> Unit) {
    val title = when (state.step) {
        SetupStep.CATEGORY -> "What do you want to control?"
        SetupStep.BRAND -> state.existingDeviceName?.let { "New codes for $it" } ?: "Choose the brand"
        SetupStep.CONNECTION -> "How should it connect?"
        SetupStep.TEST -> "Find the right codes"
        SetupStep.TV -> if (state.tv.codeNeeded) "Enter the code on the TV" else "Find your TV"
        SetupStep.NAME -> "Name this remote"
    }
    Scaffold(topBar = { AppTopBar(title = title, onBack = onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
            LinearProgressIndicator(
                progress = { (state.step.ordinal + 1f) / SetupStep.entries.size },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                drawStopIndicator = {},
            )
            AnimatedContent(state.step, label = "step") { step ->
                Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
                    val width = Modifier.widthIn(max = 560.dp).fillMaxSize()
                    when (step) {
                        SetupStep.CATEGORY -> CategoryStep(state, actions, width)
                        SetupStep.BRAND -> BrandStep(state, actions, width)
                        SetupStep.CONNECTION -> ConnectionStep(state, actions, width)
                        SetupStep.TEST -> TestStep(state, actions, width)
                        SetupStep.TV -> TvStep(state.tv, actions, width)
                        SetupStep.NAME -> NameStep(state, actions, width)
                    }
                }
            }
        }
    }
}

internal val stepPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)

@Composable
private fun CategoryStep(state: SetupState, actions: SetupActions, modifier: Modifier) {
    LazyColumn(modifier, contentPadding = stepPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(state.categories, key = { it.category }) { row ->
            InfoRow(
                title = row.category.displayName,
                subtitle = "${count(row.brands, "brand")}, ${count(row.profiles, "remote")}",
                icon = row.category.icon,
                onClick = { actions.selectCategory(row.category) },
            )
        }
    }
}

@Composable
private fun BrandStep(state: SetupState, actions: SetupActions, modifier: Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    val matches = state.brands.filter { it.name.contains(query.trim(), ignoreCase = true) }
    LazyColumn(modifier, contentPadding = stepPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search brands") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = CircleShape,
            )
        }
        if (state.error != null) item(key = "error") { ErrorText(state.error) }
        if (state.canUseWifi) {
            item(key = "wifi") {
                InfoRow(
                    title = "Android TV or Google TV",
                    subtitle = "Any brand, over Wi-Fi. No infrared needed.",
                    icon = Icons.Rounded.Wifi,
                    onClick = actions.openTvStep,
                )
            }
        }
        items(matches, key = { it.id }) { brand ->
            InfoRow(title = brand.name, subtitle = count(brand.profiles, "remote"), onClick = { actions.selectBrand(brand) })
        }
        item(key = "all") {
            InfoRow(
                title = if (query.isBlank()) "My brand isn't listed" else "Try every code for \"${query.trim()}\"",
                subtitle = "Many brands use the same electronics, so another brand's codes may work.",
                icon = Icons.Rounded.TravelExplore,
                iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                iconContent = MaterialTheme.colorScheme.onTertiaryContainer,
                onClick = { actions.searchAllBrands(query) },
            )
        }
        item(key = "import") {
            InfoRow(
                title = "Import an .ir file",
                subtitle = "Use a remote you saved or downloaded.",
                icon = Icons.Rounded.FileOpen,
                iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                iconContent = MaterialTheme.colorScheme.onSecondaryContainer,
                onClick = actions.importFile,
            )
        }
    }
}

@Composable
private fun ConnectionStep(state: SetupState, actions: SetupActions, modifier: Modifier) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(stepPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.connections.forEach { transmitter ->
            InfoRow(
                title = if (transmitter == SetupState.ANDROID_TV) "Wi-Fi, for Android TV or Google TV" else transmitter.name,
                subtitle = when (transmitter.connection) {
                    ConnectionType.BUILT_IN_IR -> "Built into this phone. Point the top edge at the appliance."
                    ConnectionType.TASMOTA_IR_BRIDGE -> "Wi-Fi IR bridge at ${transmitter.bridge?.host}"
                    ConnectionType.ANDROID_TV -> "No infrared needed. Choose this if your TV has the Google Play Store."
                },
                icon = when (transmitter.connection) {
                    ConnectionType.BUILT_IN_IR -> Icons.Rounded.SettingsRemote
                    ConnectionType.TASMOTA_IR_BRIDGE -> Icons.Rounded.Router
                    ConnectionType.ANDROID_TV -> Icons.Rounded.Wifi
                },
                onClick = { actions.selectTransmitter(transmitter) },
                trailing = { RadioButton(selected = transmitter == state.transmitter, onClick = null) },
            )
        }
        if (state.transmitters.isEmpty()) {
            Text("This phone can't send infrared", style = MaterialTheme.typography.titleLarge)
            Text(
                "Infrared needs a small light in the phone, and this one doesn't have it. No app can change that. " +
                    "A Wi-Fi IR bridge placed near the appliance can send the signals instead.",
            )
        }
        OutlinedButton(onClick = actions.openConnections, Modifier.fillMaxWidth()) { Text("Set up a Wi-Fi IR bridge") }
        Button(onClick = actions.startTesting, Modifier.fillMaxWidth(), enabled = state.transmitter != null) { Text("Continue") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TestStep(state: SetupState, actions: SetupActions, modifier: Modifier) {
    val finder = state.finder ?: return
    val test = finder.nextTest
    var choosingModel by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(stepPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (test == null) {
            if (finder.candidate == null) NothingLeft(state, finder, actions)
            return@Column
        }

        val candidate = finder.candidate!!
        Text(
            "Point at the appliance and press the button below.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        val shared = candidate.brand.isNotEmpty() && !candidate.brand.equals(state.brandName, ignoreCase = true)
        Text(
            count(finder.codesLeft, "code") + " left to try" + if (shared) " · from ${candidate.brand}" else "",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Surface(
            onClick = actions.sendTest,
            enabled = !state.sending,
            modifier = Modifier.size(168.dp),
            shape = CircleShape,
            color = if (test.key?.group == KeyGroup.POWER) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.primaryContainer,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (state.sending) {
                    CircularProgressIndicator(Modifier.size(44.dp), color = MaterialTheme.colorScheme.onSurface)
                } else {
                    Icon(test.key?.icon ?: Icons.Rounded.SettingsRemote, contentDescription = null, Modifier.size(52.dp))
                }
                Text(test.label, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
        }

        if (state.error != null) ErrorText(state.error)
        Text(
            if (state.sent) "Did the appliance react?" else "Infrared is one-way, so only you can see whether it works.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(onClick = { actions.answer(false) }, Modifier.weight(1f).heightIn(min = 52.dp), enabled = state.sent) {
                Icon(Icons.Rounded.Close, contentDescription = null, Modifier.size(20.dp))
                Text("No, next", Modifier.padding(start = 8.dp))
            }
            Button(onClick = { actions.answer(true) }, Modifier.weight(1f).heightIn(min = 52.dp), enabled = state.sent) {
                Icon(Icons.Rounded.Check, contentDescription = null, Modifier.size(20.dp))
                Text("Yes", Modifier.padding(start = 8.dp))
            }
        }
        if (finder.profiles.size > 1) TextButton(onClick = { choosingModel = true }) { Text("Choose by model instead") }
        TextButton(onClick = actions.skipTests) { Text("Save without testing") }
    }

    if (choosingModel) {
        ModalBottomSheet(onDismissRequest = { choosingModel = false }) {
            LazyColumn(contentPadding = stepPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(finder.profiles, key = { it.id }) { profile ->
                    InfoRow(
                        title = "${profile.brand} ${profile.model}",
                        subtitle = "${count(profile.commands.size, "button")} · ${profile.status.displayName}",
                        onClick = {
                            choosingModel = false
                            actions.chooseModel(profile.id)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun NothingLeft(state: SetupState, finder: CodeFinder, actions: SetupActions) {
    if (finder.partialMatch != null) {
        Text("Only some buttons matched", style = MaterialTheme.typography.titleLarge)
        Text("At least one button worked, but no remote passed every test. You can save the closest one.", textAlign = TextAlign.Center)
        Button(onClick = actions.acceptPartialMatch, Modifier.fillMaxWidth()) { Text("Save the closest remote") }
    } else {
        Text("No code worked", style = MaterialTheme.typography.titleLarge)
        Text(
            "The appliance may use codes this app doesn't have, or it may not use infrared at all. Before giving up, move " +
                "closer, point directly at it and make sure nothing blocks its sensor.",
            textAlign = TextAlign.Center,
        )
    }
    if (state.otherBrandsLeft) {
        Button(onClick = actions.tryOtherBrands, Modifier.fillMaxWidth()) { Text("Try codes from other brands") }
    }
    if (state.canUseWifi) {
        OutlinedButton(onClick = actions.openTvStep, Modifier.fillMaxWidth()) { Text("Connect over Wi-Fi (Android TV)") }
    }
    OutlinedButton(onClick = actions.restartSearch, Modifier.fillMaxWidth()) { Text("Start over") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NameStep(state: SetupState, actions: SetupActions, modifier: Modifier) {
    val suggestion = listOf(state.brandName, state.category?.displayName.orEmpty()).filter { it.isNotBlank() }.joinToString(" ")
    var name by rememberSaveable { mutableStateOf(suggestion) }
    var room by rememberSaveable { mutableStateOf("") }
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(stepPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
        OutlinedTextField(room, { room = it }, Modifier.fillMaxWidth(), label = { Text("Room (optional)") }, singleLine = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.rooms.forEach { FilterChip(selected = it == room, onClick = { room = it }, label = { Text(it) }) }
        }
        if (!state.confirmedByUser && state.transmitter != SetupState.ANDROID_TV) {
            Text(
                "These codes are saved as untested. You can switch to others at any time.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Button(onClick = { actions.save(name, room) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = name.isNotBlank()) {
            Text("Save remote")
        }
    }
}

@Composable
internal fun ErrorText(text: String) = Text(text, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)

internal fun count(n: Int, noun: String) = if (n == 1) "1 $noun" else "$n ${noun}s"
