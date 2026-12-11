@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.myquest.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.myquest.protocol.setup.SetupEvent
import com.myquest.protocol.setup.SetupMode
import com.myquest.protocol.setup.StepStatus
import com.myquest.ui.MainViewModel
import com.myquest.ui.Screen
import com.myquest.ui.components.SectionCard
import com.myquest.ui.components.WifiNetworksCard
import kotlinx.coroutines.launch

@Composable
fun SetupScreen(viewModel: MainViewModel, screen: Screen.Setup) {
    val scope = rememberCoroutineScope()
    val anonymous = screen.mode == SetupMode.AnonymousAutomatic

    var oculusToken by remember { mutableStateOf("") }
    var oculusUserId by remember { mutableStateOf("") }
    var metaToken by remember { mutableStateOf("") }
    var metaUserId by remember { mutableStateOf("") }
    var anonymousToken by remember { mutableStateOf("0") }
    var anonymousUserId by remember { mutableStateOf("1") }
    var blockSystemUpdate by remember { mutableStateOf(true) }
    var showNetworks by remember { mutableStateOf(false) }
    val headsetOnline = viewModel.deviceStatus?.wifiConnected

    val reachesMeta = viewModel.deviceStatus?.wifiOculusReachable
    val updatePercent = viewModel.deviceStatus?.headsetUpdatePercent ?: 0
    val updateDownloading = viewModel.deviceStatus?.otaAvailable == true && updatePercent in 1..99

    LaunchedEffect(screen.address) { viewModel.refreshWifi() }
    LaunchedEffect(screen.address, blockSystemUpdate) { viewModel.setHeadsetUpdatesBlocked(blockSystemUpdate) }
    LaunchedEffect(headsetOnline) {
        if (headsetOnline == false && viewModel.wifiNetworks.isEmpty()) viewModel.scanWifi()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { viewModel.back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                if (anonymous) "Anonymous setup" else "Logged-in setup",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard {
                Text("Firmware", style = MaterialTheme.typography.titleLarge)
                OptionToggle("Keep current firmware (block system update)", blockSystemUpdate) { blockSystemUpdate = it }
                Text(
                    when (viewModel.headsetUpdatesEnabled) {
                        false -> "System updates are off on the headset."
                        true -> "System updates are on. The headset will download an update once it is online."
                        null -> "Checking the headset's update setting…"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (updateDownloading) {
                    Text(
                        "The headset has already started downloading an update ($updatePercent%). To stay on this firmware, factory reset it and start again.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Headset Wi-Fi", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.refreshWifi() }) { Text("Refresh") }
                }
                when (headsetOnline) {
                    true -> {
                        val ssid = viewModel.wifiStatus?.currentNetwork?.ssid
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                if (ssid.isNullOrBlank()) "Connected" else "Connected to $ssid",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { showNetworks = !showNetworks }) {
                                Text(if (showNetworks) "Hide" else "Change")
                            }
                        }
                        if (reachesMeta == false) {
                            Text(
                                "This network cannot reach Meta's servers. If setup stalls at the update check, switch the headset to another network.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    false -> Text(
                        "The headset is not on Wi-Fi yet. Start setup first; when it asks for Wi-Fi, pick a network below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    null -> Text(
                        "Checking the headset's connection…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (headsetOnline == false || showNetworks) {
                WifiNetworksCard(viewModel, blockUpdatesFirst = blockSystemUpdate)
            }

            SectionCard {
                if (anonymous) {
                    Text("Anonymous", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Adds a local placeholder account so the headset's own setup can finish without a real Meta account. The headset must be on Wi-Fi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = anonymousToken,
                        onValueChange = { anonymousToken = it },
                        label = { Text("Account token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = anonymousUserId,
                        onValueChange = { anonymousUserId = it },
                        label = { Text("Account user id") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text("Account", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Provide both access tokens and the Oculus user id. The headset must be on Wi-Fi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = oculusToken,
                        onValueChange = { oculusToken = it },
                        label = { Text("Oculus access token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = oculusUserId,
                        onValueChange = { oculusUserId = it },
                        label = { Text("Oculus user id") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = metaToken,
                        onValueChange = { metaToken = it },
                        label = { Text("Meta access token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = metaUserId,
                        onValueChange = { metaUserId = it },
                        label = { Text("Meta user id (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Button(
                onClick = {
                    scope.launch {
                        val options = viewModel.buildSetupOptions(
                            address = screen.address,
                            mode = screen.mode,
                            oculusToken = oculusToken,
                            oculusUserId = oculusUserId,
                            metaToken = metaToken,
                            metaUserId = metaUserId,
                            anonymousToken = anonymousToken,
                            anonymousUserId = anonymousUserId,
                            blockSystemUpdate = blockSystemUpdate,
                        )
                        viewModel.runSetup(screen.mode, options)
                    }
                },
                enabled = !viewModel.setupRunning,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (viewModel.setupRunning) "Running…" else "Start setup")
            }
            if (headsetOnline == false) {
                Text(
                    "You can start now. The app adds the account first, then waits for you to connect the headset to Wi-Fi above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (viewModel.setupEvents.isNotEmpty()) {
                SetupProgress(viewModel)
            }

            if (viewModel.setupFinished != null && anonymous) {
                SectionCard {
                    Text("Pairing-code screen", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "If the headset is waiting on the \"connect with the Meta Quest app\" screen with a code, tap this while that screen is showing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = { viewModel.signHeadsetIn() },
                        enabled = !viewModel.signingIn && !viewModel.setupRunning,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (viewModel.signingIn) "Sending…" else "Sign headset in now") }
                }
            }

            if (viewModel.setupFinished != null) {
                Button(
                    onClick = { viewModel.resetTo(Screen.Home) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Done") }
            }
        }
    }
}

@Composable
private fun OptionToggle(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SetupProgress(viewModel: MainViewModel) {
    val steps = remember(viewModel.setupEvents) { reduceSteps(viewModel.setupEvents) }
    SectionCard {
        Text("Progress", style = MaterialTheme.typography.titleLarge)
        steps.forEach { step ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StepIcon(step.status)
                Column(modifier = Modifier.weight(1f)) {
                    Text(step.title, style = MaterialTheme.typography.bodyLarge)
                    step.detail?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        when (viewModel.setupFinished) {
            true -> Text("Setup complete", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            false -> Text("Setup is not finished yet", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
            null -> Unit
        }
        viewModel.setupSummary?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StepIcon(status: StepStatus) {
    when (status) {
        StepStatus.Running -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        StepStatus.Done -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        StepStatus.Skipped -> Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        StepStatus.Failed -> Icon(Icons.Rounded.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
    }
}

private data class StepRow(val id: String, val title: String, val status: StepStatus, val detail: String?)

private fun reduceSteps(events: List<SetupEvent>): List<StepRow> {
    val map = LinkedHashMap<String, StepRow>()
    for (event in events) {
        when (event) {
            is SetupEvent.StepStarted -> map[event.id] = StepRow(event.id, event.title, StepStatus.Running, null)
            is SetupEvent.StepFinished -> {
                val existing = map[event.id]
                val title = existing?.title ?: event.id
                map[event.id] = StepRow(event.id, title, event.status, event.detail)
            }
            is SetupEvent.StepProgress -> map[event.id]?.let { map[event.id] = it.copy(detail = event.detail) }
            is SetupEvent.Completed -> Unit
        }
    }
    return map.values.toList()
}
