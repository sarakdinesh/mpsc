package com.universalremote.features.devices

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalremote.core.hardware.FoundTv
import com.universalremote.core.hardware.LanAddress
import com.universalremote.core.hardware.LocalAddress
import com.universalremote.core.hardware.NetworkReport
import com.universalremote.core.ui.InfoRow
import com.universalremote.core.ui.SectionTitle
import com.universalremote.protocols.androidtv.AndroidTvPairing

@Composable
internal fun TvStep(tv: TvSetup, actions: SetupActions, modifier: Modifier) {
    val scroll = rememberScrollState()
    // The report is shown first, but the button that asks for it is at the end.
    LaunchedEffect(tv.report) { if (tv.report != null) scroll.animateScrollTo(0) }
    Column(
        modifier.verticalScroll(scroll).padding(stepPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (tv.codeNeeded) EnterCode(tv, actions) else ChooseTv(tv, actions)
    }
}

@Composable
private fun ChooseTv(tv: TvSetup, actions: SetupActions) {
    var address by rememberSaveable { mutableStateOf("") }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant

    if (tv.report != null) ReportCard(tv.report)
    Text("Turn the TV on and connect it to the same Wi-Fi as this phone. It will show a code to enter here.")
    if (tv.error != null) ErrorText(tv.error)
    val phone = tv.search.phoneAddress
    tv.search.found.forEach { found ->
        InfoRow(
            title = found.name.ifEmpty { "Android TV" },
            subtitle = found.host,
            icon = Icons.Rounded.Tv,
            onClick = { if (!tv.busy) actions.pairWith(found) },
        )
    }
    if (tv.searching && phone == null) {
        ErrorText("This phone isn't on Wi-Fi. Connect it to the same Wi-Fi as the TV.")
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(if (tv.busy) "Contacting the TV…" else "Looking for TVs…", color = quiet)
        }
    }
    if (tv.search.checkedAll && tv.search.found.isEmpty() && phone != null) NothingFound(phone)

    SectionTitle("TV not in the list?", Modifier.padding(top = 16.dp))
    Text(
        "Enter its IP address. On the TV, look under Settings, Network, and then your Wi-Fi's name." +
            phone?.commonStart?.let { " It should start with $it." }.orEmpty(),
        style = MaterialTheme.typography.bodyMedium,
        color = quiet,
    )
    val host = LanAddress.parse(address)
    OutlinedTextField(
        value = address,
        onValueChange = { address = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("IP address") },
        placeholder = { Text("192.168.1.20") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
    )
    OutlinedButton(
        onClick = { host?.let { actions.pairWith(FoundTv(name = "", host = it.ip)) } },
        modifier = Modifier.fillMaxWidth(),
        enabled = host != null && !tv.busy,
    ) { Text("Connect") }

    SectionTitle("Still not working?", Modifier.padding(top = 16.dp))
    Text(
        "The check shows which devices answer and what kind of remote control they offer. Enter the TV's IP address above " +
            "first to have it checked thoroughly. Nothing leaves your phone unless you share the report.",
        style = MaterialTheme.typography.bodyMedium,
        color = quiet,
    )
    OutlinedButton({ actions.checkNetwork(host?.ip) }, Modifier.fillMaxWidth(), enabled = !tv.checking && !tv.busy) {
        Text(if (tv.checking) "Checking… this can take two minutes" else "Check my network")
    }
}

/** Everything on the phone's network was checked, so the cause is almost always one of these. */
@Composable
private fun NothingFound(phone: LocalAddress) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.tertiaryContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("No Android TV found yet", style = MaterialTheme.typography.titleMedium)
            Text("This phone's address is ${phone.ip}. Check on the TV:")
            Text("1. It uses the same Wi-Fi name as this phone, not a guest network or mobile data.")
            Text("2. In the Play Store, \"Android TV Remote Service\" is installed and up to date. Then restart the TV.")
        }
    }
}

@Composable
private fun ReportCard(report: NetworkReport) {
    val context = LocalContext.current
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(report.verdict, style = MaterialTheme.typography.titleMedium)
            Button(onClick = {
                val text = "Universal Remote network check\n${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n" +
                    "${report.verdict}\n${report.details}"
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, null))
            }) { Text("Share this report") }
            Text(report.details, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun EnterCode(tv: TvSetup, actions: SetupActions) {
    var code by rememberSaveable { mutableStateOf("") }
    val complete = code.length == AndroidTvPairing.CODE_LENGTH && !tv.busy
    Text("The TV is showing six letters and numbers.")
    OutlinedTextField(
        value = code,
        onValueChange = { typed ->
            code = typed.uppercase().filter { it in "0123456789ABCDEF" }.take(AndroidTvPairing.CODE_LENGTH)
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Code") },
        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 28.sp, letterSpacing = 8.sp, textAlign = TextAlign.Center),
        singleLine = true,
        isError = tv.error != null,
        supportingText = tv.error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            // Keeps letters and digits on one keyboard and out of the suggestions.
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { if (complete) actions.submitCode(code) }),
    )
    Button(onClick = { actions.submitCode(code) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = complete) {
        if (tv.busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text("Pair")
    }
}
