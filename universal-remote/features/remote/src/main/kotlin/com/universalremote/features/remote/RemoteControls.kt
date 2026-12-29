package com.universalremote.features.remote

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.universalremote.core.database.user.RemoteButton
import com.universalremote.core.ui.icon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the controls need to send commands. */
class KeySender(
    val vibrate: Boolean,
    val press: (RemoteButton) -> Unit,
    val startHold: (RemoteButton) -> Unit,
    val stopHold: () -> Unit,
)

/** Time a finger must rest before a key starts repeating; also what keeps a scroll from triggering a key. */
private const val HOLD_DELAY_MS = 180L

/** A touch surface for one button. Repeating keys keep sending while held; others send once, on release. */
@Composable
fun RemoteKeySurface(
    button: RemoteButton,
    sender: KeySender,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val currentSender by rememberUpdatedState(sender)
    val currentButton by rememberUpdatedState(button)
    val scope = rememberCoroutineScope()
    var down by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (down) 0.95f else 1f, label = "press")
    val color by animateColorAsState(
        if (down) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else container, label = "press color",
    )

    fun tick() {
        if (currentSender.vibrate) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(container)
            .background(color)
            .pointerInput(button.id) {
                detectTapGestures(
                    onPress = {
                        down = true
                        var holding = false
                        val timer = scope.launch {
                            delay(HOLD_DELAY_MS)
                            if (currentButton.key?.repeats == true) {
                                holding = true
                                tick()
                                currentSender.startHold(currentButton)
                            }
                        }
                        try {
                            // False when the touch turned into a scroll.
                            val released = tryAwaitRelease()
                            timer.cancel()
                            if (released && !holding) {
                                tick()
                                currentSender.press(currentButton)
                            }
                        } finally {
                            // Also reached when the screen goes away mid-press; the key must not keep sending.
                            timer.cancel()
                            down = false
                            if (holding) currentSender.stopHold()
                        }
                    },
                )
            }
            .clearAndSetSemantics {
                contentDescription = button.label
                role = Role.Button
                onClick { currentSender.press(currentButton); true }
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** A key showing its icon, or its label when no icon is clearer. */
@Composable
fun LabeledKey(button: RemoteButton, sender: KeySender, modifier: Modifier = Modifier, showLabel: Boolean = true) {
    RemoteKeySurface(button, sender, modifier.heightIn(min = 60.dp)) {
        val icon = button.key?.icon
        Column(
            Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
            if (icon == null || showLabel) {
                Text(
                    button.label,
                    style = if (icon == null) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Fixed-column grid that sizes to its content, so it can live inside the scrolling remote. */
@Composable
fun KeyGrid(buttons: List<RemoteButton>, columns: Int, item: @Composable (RemoteButton, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        buttons.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { item(it, Modifier.weight(1f)) }
                repeat(columns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun DPad(pad: RemoteLayout.DPad, sender: KeySender, modifier: Modifier = Modifier) {
    Box(
        modifier.widthIn(max = 260.dp).aspectRatio(1f).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        @Composable
        fun Arrow(button: RemoteButton?, icon: ImageVector, alignment: Alignment, vertical: Boolean) {
            if (button == null) return
            val size = if (vertical) Modifier.fillMaxWidth(0.42f).fillMaxHeight(0.29f) else Modifier.fillMaxWidth(0.29f).fillMaxHeight(0.42f)
            RemoteKeySurface(button, sender, size.align(alignment), RoundedCornerShape(50), Color.Transparent) {
                Icon(icon, contentDescription = null, Modifier.size(34.dp))
            }
        }
        Arrow(pad.up, Icons.Rounded.KeyboardArrowUp, Alignment.TopCenter, vertical = true)
        Arrow(pad.down, Icons.Rounded.KeyboardArrowDown, Alignment.BottomCenter, vertical = true)
        Arrow(pad.left, Icons.AutoMirrored.Rounded.KeyboardArrowLeft, Alignment.CenterStart, vertical = false)
        Arrow(pad.right, Icons.AutoMirrored.Rounded.KeyboardArrowRight, Alignment.CenterEnd, vertical = false)
        if (pad.ok != null) {
            RemoteKeySurface(
                pad.ok, sender, Modifier.align(Alignment.Center).fillMaxSize(0.4f), CircleShape,
                MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text("OK", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

/** Tall up/down pair, like the volume key on a real remote. */
@Composable
fun RockerKey(rocker: RemoteLayout.Rocker, sender: KeySender, modifier: Modifier = Modifier) {
    val isChannel = rocker.name == "Channel"
    Column(
        modifier.width(76.dp).height(190.dp).clip(RoundedCornerShape(38.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Half(rocker.up, if (isChannel) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.Add, sender)
        Text(
            rocker.name,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Half(rocker.down, if (isChannel) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.Remove, sender)
    }
}

@Composable
private fun ColumnScope.Half(button: RemoteButton?, icon: ImageVector, sender: KeySender) {
    if (button == null) {
        Box(Modifier.weight(1f))
    } else {
        RemoteKeySurface(button, sender, Modifier.weight(1f).fillMaxWidth(), RoundedCornerShape(38.dp), Color.Transparent) {
            Icon(icon, contentDescription = null, Modifier.size(30.dp))
        }
    }
}
