@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.myquest.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.myquest.protocol.setup.SetupOptions
import com.myquest.protocol.setup.StepStatus
import com.myquest.ui.MainViewModel
import com.myquest.ui.Screen
import com.myquest.ui.components.SectionCard
import com.myquest.ui.components.SupportingText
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
    var anonymousToken by remember { mutableStateOf(SetupOptions.DEFAULT_ANONYMOUS_TOKEN) }
    var anonymousUserId by remember { mutableStateOf(SetupOptions.DEFAULT_ANONYMOUS_USER_ID) }
    var blockSystemUpdate by remember { mutableStateOf(true) }
    var restartWhenDone by remember { mutableStateOf(true) }
    val modern = viewModel.modernFirmware
    val paired = viewModel.headsetPaired
    var showNetworks by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    val headsetOnline = viewModel.deviceStatus?.wifiConnected

    val reachesMeta = viewModel.deviceStatus?.wifiOculusReachable
    val updatePercent = viewModel.deviceStatus?.headsetUpdatePercent ?: 0
    val updateDownloading = viewModel.deviceStatus?.otaAvailable == true && updatePercent in 1..99
    val missingTokens = !anonymous && (oculusToken.isBlank() || oculusUserId.isBlank() || metaToken.isBlank())

    val leave = { if (viewModel.setupRunning) confirmLeave = true else viewModel.back() }

    BackHandler(enabled = viewModel.setupRunning) { confirmLeave = true }

    LaunchedEffect(screen.address) { viewModel.refreshWifi() }
    LaunchedEffect(screen.address, blockSystemUpdate) { viewModel.setHeadsetUpdatesBlocked(blockSystemUpdate) }
    LaunchedEffect(headsetOnline, paired) {
        if (headsetOnline == false && viewModel.wifiNetworks.isEmpty() && (!modern || paired)) viewModel.scanWifi()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { leave() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                if (anonymous) "Setup without an account" else "Setup with account tokens",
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
            SectionCard(container = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)) {
                Text("How this works", style = MaterialTheme.typography.titleLarge)
                if (modern) {
                    GuideLine("1", "Tap Start setup and keep the phone near the headset. This takes a few seconds.")
                    GuideLine("2", "The phone pairs with the headset, gives it an account and switches off its welcome screens.")
                    GuideLine("3", "The headset restarts and opens at its home screen. Wi-Fi is optional and can be set up afterwards.")
                } else {
                    GuideLine("1", "Tap Start setup and keep the phone near the headset. This takes a few minutes.")
                    GuideLine("2", "When asked, pick a Wi-Fi network for the headset on this screen.")
                    GuideLine(
                        "3",
                        "The headset still shows its own welcome screens afterwards. Click through them with a controller, or with the Remote in this app; its Meta button gets past the last screen.",
                    )
                }
            }

            if (modern) {
                SectionCard {
                    Text("When it is done", style = MaterialTheme.typography.titleLarge)
                    OptionToggle("Restart the headset", restartWhenDone) { restartWhenDone = it }
                    SupportingText(
                        if (restartWhenDone) {
                            "The headset restarts about 10 seconds after setup and comes up at its home screen."
                        } else {
                            "The headset keeps showing its welcome screen until you restart it. Leave this off to set up Wi-Fi here first."
                        },
                    )
                    SupportingText(
                        "This firmware does not let a phone turn system updates off, so the headset may update itself once it is online.",
                    )
                }
            } else {
                SectionCard {
                    Text("Firmware", style = MaterialTheme.typography.titleLarge)
                    OptionToggle("Keep the current firmware", blockSystemUpdate) { blockSystemUpdate = it }
                    SupportingText(
                        when (viewModel.controls.otaEnabled) {
                            false -> "System updates are off on the headset, so it stays on its current firmware."
                            true -> "System updates are on. The headset will download an update once it is online."
                            null -> "Checking the headset's update setting…"
                        },
                    )
                    if (updateDownloading) {
                        SupportingText(
                            "The headset has already started downloading an update ($updatePercent%). To stay on this firmware, factory reset it and start again.",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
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
                            SupportingText(
                                "This network cannot reach Meta's servers. If setup stalls at the update check, switch the headset to another network.",
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    false -> SupportingText(
                        when {
                            modern && !paired ->
                                "Optional. This headset only takes Wi-Fi from a paired phone, so networks appear here once setup has paired it."
                            modern -> "Optional. Pick a network below to put the headset online."
                            blockSystemUpdate ->
                                "The headset is not on Wi-Fi yet. Pick a network below; system updates are switched off first."
                            else -> "The headset is not on Wi-Fi yet. Pick a network below."
                        },
                    )
                    null -> SupportingText("Checking the headset's connection…")
                }
            }

            if ((headsetOnline == false || showNetworks) && (!modern || paired)) {
                WifiNetworksCard(viewModel, blockUpdatesFirst = blockSystemUpdate && !modern)
            }

            SectionCard {
                if (anonymous) {
                    Text("Local account", style = MaterialTheme.typography.titleLarge)
                    SupportingText(
                        "MyQuest gives the headset a placeholder account, so its setup can finish without a Meta account. Nothing is sent to Meta by this phone.",
                    )
                    SupportingText(
                        "The placeholder only exists on the headset. Once the headset is online, Meta's servers reject it and the headset may ask you to sign in.",
                    )
                    TextButton(onClick = { showAdvanced = !showAdvanced }) {
                        Text(if (showAdvanced) "Hide advanced" else "Advanced")
                    }
                    if (showAdvanced) {
                        SupportingText("The placeholder values sent to the headset. Leave them as they are unless you know you need others.")
                        OutlinedTextField(
                            value = anonymousToken,
                            onValueChange = { anonymousToken = it },
                            label = { Text("Placeholder token") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = anonymousUserId,
                            onValueChange = { anonymousUserId = it },
                            label = { Text("Placeholder user id") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    Text("Account tokens", style = MaterialTheme.typography.titleLarge)
                    SupportingText(
                        "Signs the headset in with tokens from an existing Meta account session. MyQuest does not log in for you, and this mode has not been verified against real accounts yet.",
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

            if (viewModel.setupRunning) {
                OutlinedButton(onClick = { viewModel.stopSetup() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Stop setup")
                }
            } else {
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
                                restartWhenDone = restartWhenDone,
                            )
                            viewModel.runSetup(options)
                        }
                    },
                    enabled = !missingTokens,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (viewModel.setupFinished == null) "Start setup" else "Run setup again")
                }
            }
            if (missingTokens) {
                SupportingText("Fill in both access tokens and the Oculus user id to start.")
            }

            if (viewModel.setupEvents.isNotEmpty()) {
                SetupProgress(viewModel)
            }

            if (viewModel.setupFinished == true && modern) {
                Button(onClick = { viewModel.restartHeadset() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Restart headset now")
                }
            }

            if (viewModel.setupFinished != null && anonymous && !modern) {
                SectionCard {
                    Text("Stuck on a pairing code?", style = MaterialTheme.typography.titleLarge)
                    SupportingText(
                        "If the headset shows \"connect with the Meta Quest app\" and a code, tap this while that screen is showing.",
                    )
                    Button(
                        onClick = { viewModel.signHeadsetIn() },
                        enabled = !viewModel.signingIn && !viewModel.setupRunning,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (viewModel.signingIn) "Sending…" else "Send the account again") }
                }
            }

            if (viewModel.setupFinished != null) {
                OutlinedButton(
                    onClick = { viewModel.back() },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Back to headset") }
            }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Stop setup?") },
            text = { Text("Setup is still running. Leaving this screen stops it; you can start it again later.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    viewModel.back()
                }) { Text("Stop and leave") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) { Text("Keep running") }
            },
        )
    }
}

@Composable
private fun GuideLine(number: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(number, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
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
            true -> if (viewModel.modernFirmware) {
                Text("Setup finished", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            } else {
                Text("Done on the phone side", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                SupportingText("Now put the headset on and finish its welcome screens with a controller or the Remote.")
            }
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
