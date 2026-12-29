package com.universalremote.features.remote

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.universalremote.core.database.user.RemoteButton
import com.universalremote.core.model.CommandError
import com.universalremote.core.model.ControllerState
import com.universalremote.core.model.RemoteKey
import com.universalremote.core.ui.AppTopBar
import com.universalremote.core.ui.SectionTitle
import com.universalremote.core.ui.icon

@Composable
fun RemoteRoute(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onFindOtherCodes: (Long) -> Unit,
    onOpenConnections: () -> Unit,
    viewModel: RemoteViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onVisible()
        onStopOrDispose { viewModel.onHidden() }
    }
    when (val current = state) {
        RemoteUiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        RemoteUiState.Gone -> LaunchedEffect(Unit) { onBack() }
        is RemoteUiState.Ready -> RemoteScreen(
            state = current,
            sender = remember(viewModel, current.vibrate) {
                KeySender(current.vibrate, viewModel::press, viewModel::startHold, viewModel::stopHold)
            },
            onBack = onBack,
            onEdit = { onEdit(viewModel.deviceId) },
            onWorks = { viewModel.answerWorks(true) },
            onDoesNotWork = {
                viewModel.answerWorks(false)
                if (current.device.tv == null) onFindOtherCodes(viewModel.deviceId)
            },
            onOpenConnections = onOpenConnections,
            onDismissError = viewModel::dismissError,
            onRetry = viewModel::retry,
            onPairAgain = { onFindOtherCodes(viewModel.deviceId) },
        )
    }
}

@Composable
fun RemoteScreen(
    state: RemoteUiState.Ready,
    sender: KeySender,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onWorks: () -> Unit,
    onDoesNotWork: () -> Unit,
    onOpenConnections: () -> Unit,
    onDismissError: () -> Unit,
    onRetry: () -> Unit,
    onPairAgain: () -> Unit,
) {
    val summary = state.device.summary
    val isTv = state.device.tv != null
    val connection = if (isTv && state.connection == ControllerState.CONNECTING) "Connecting…" else summary.connection.displayName
    Scaffold(
        topBar = {
            AppTopBar(
                title = summary.name,
                subtitle = listOf(summary.room, connection).filter { it.isNotBlank() }.joinToString(" · "),
                onBack = onBack,
                actions = { IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = "Edit remote") } },
            )
        },
        bottomBar = {
            Column {
                AnimatedVisibility(state.error != null) {
                    val error = state.error
                    Notice(error?.message.orEmpty(), isError = true) {
                        TextButton(onClick = onDismissError) { Text("Dismiss") }
                        when {
                            error !is CommandError.Tv -> Unit
                            error.needsPairing -> FilledTonalButton(onClick = onPairAgain) { Text("Pair again") }
                            else -> FilledTonalButton(onClick = onRetry) { Text("Try again") }
                        }
                    }
                }
                AnimatedVisibility(state.askIfItWorks) {
                    Notice("Did ${summary.name} respond?") {
                        TextButton(onClick = onDoesNotWork) { Text(if (isTv) "No" else "No, try other codes") }
                        FilledTonalButton(onClick = onWorks) { Text("Yes") }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 480.dp).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                if (!isTv && state.connection == ControllerState.UNAVAILABLE) {
                    Notice("Nothing can send IR yet. Choose a transmitter to use this remote.", isError = true) {
                        TextButton(onClick = onOpenConnections) { Text("Connections") }
                    }
                }
                RemoteBody(state.layout, sender)
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun RemoteBody(layout: RemoteLayout, sender: KeySender) {
    if (layout.favorites.isNotEmpty()) Keys("Favorites", layout.favorites, sender)

    if (layout.top.isNotEmpty()) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            layout.top.forEach { RoundKey(it, sender) }
        }
    }

    val rockers = listOfNotNull(layout.volume, layout.channel, layout.fanSpeed, layout.brightness)
    val pad = layout.dpad
    if (pad != null) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) { DPad(pad, sender) }
    }
    if (layout.menu.isNotEmpty()) KeyGrid(layout.menu, columns = 4) { b, m -> LabeledKey(b, sender, m) }
    if (rockers.isNotEmpty() || layout.numbers.isNotEmpty()) {
        var showNumbers by rememberSaveable { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            rockers.take(1).forEach { RockerKey(it, sender) }
            if (layout.numbers.isNotEmpty()) {
                FilledTonalButton(onClick = { showNumbers = !showNumbers }) {
                    Icon(Icons.Rounded.Dialpad, contentDescription = null, Modifier.size(20.dp))
                    Text(if (showNumbers) "Hide" else "123", Modifier.padding(start = 8.dp))
                }
            }
            rockers.drop(1).forEach { RockerKey(it, sender) }
        }
        AnimatedVisibility(showNumbers) {
            KeyGrid(layout.numbers, columns = 3) { button, modifier ->
                RemoteKeySurface(button, sender, modifier.height(60.dp)) {
                    Text(button.label, style = MaterialTheme.typography.headlineSmall)
                }
            }
        }
    }

    Keys(null, layout.fan, sender, columns = 3)
    Keys(null, layout.light, sender, columns = 3)
    Keys(null, layout.media, sender)
    if (layout.colors.isNotEmpty()) {
        KeyGrid(layout.colors, columns = 4) { button, modifier ->
            RemoteKeySurface(button, sender, modifier.height(36.dp), container = button.key.swatch()) {}
        }
    }
    Keys("Apps", layout.apps, sender, columns = 3)
    Keys("Inputs", layout.inputs, sender)
    Keys("Channels", layout.channelExtras, sender, columns = 3)
    Keys("Picture and sound", layout.pictureAndSound, sender)
    Keys("More buttons", layout.more, sender, columns = 3)
}

@Composable
private fun Keys(title: String?, buttons: List<RemoteButton>, sender: KeySender, columns: Int = 4) {
    if (buttons.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (title != null) SectionTitle(title)
        KeyGrid(buttons, columns) { button, modifier -> LabeledKey(button, sender, modifier) }
    }
}

@Composable
private fun RoundKey(button: RemoteButton, sender: KeySender) {
    val isPower = button.key == RemoteKey.POWER || button.key == RemoteKey.POWER_OFF
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RemoteKeySurface(
            button, sender, Modifier.size(68.dp), CircleShape,
            if (isPower) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            val tint = if (isPower) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            val icon = button.key?.icon
            if (icon != null) Icon(icon, contentDescription = null, Modifier.size(28.dp), tint) else Text(button.label, color = tint)
        }
        Text(button.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun RemoteKey?.swatch(): Color = when (this) {
    RemoteKey.RED -> Color(0xFFC93A32)
    RemoteKey.GREEN -> Color(0xFF2E8B45)
    RemoteKey.YELLOW -> Color(0xFFE2B51E)
    else -> Color(0xFF2D66C9)
}

@Composable
private fun Notice(text: String, isError: Boolean = false, actions: @Composable () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.medium,
        color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(text, Modifier.padding(end = 8.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.End, Alignment.CenterVertically) { actions() }
        }
    }
}
