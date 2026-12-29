@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.myquest.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.myquest.protocol.setup.NuxState
import com.myquest.protocol.setup.SetupMode
import com.myquest.ui.MainViewModel
import com.myquest.ui.Screen
import com.myquest.ui.components.CopyableCommand
import com.myquest.ui.components.HeadsetThumbnail
import com.myquest.ui.components.InfoRow
import com.myquest.ui.components.SectionCard
import com.myquest.ui.components.SupportingText
import com.myquest.ui.components.SwitchRow

@Composable
fun DeviceScreen(viewModel: MainViewModel, screen: Screen.Device) {
    val status = viewModel.deviceStatus
    val controls = viewModel.controls
    val stage = NuxState.fromCode(status?.nuxStatusCode)
    var showPinDialog by remember { mutableStateOf(false) }
    var showWipeDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { viewModel.back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Disconnect")
            }
            Text(
                screen.name ?: viewModel.model.displayName,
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
            DeviceHeader(viewModel)

            SectionCard {
                Text("Automatic setup", style = MaterialTheme.typography.titleLarge)
                SupportingText(
                    when {
                        status?.nuxCompleted == true ->
                            "This headset has already finished its first-time setup. You can still run setup again."
                        viewModel.modernFirmware ->
                            "Sets the headset up from this phone: pairs it, adds an account and skips its welcome screens, so it opens straight at the home screen."
                        else ->
                            "Sets the headset up from this phone: pairs it, keeps its firmware, adds an account and connects it to Wi-Fi."
                    },
                )
                if (viewModel.modernFirmware && !viewModel.headsetPaired) {
                    SupportingText(
                        "This headset is not paired with this phone yet. Setup pairs it; Wi-Fi and most switches below only work after that.",
                    )
                }
                Button(
                    onClick = { viewModel.navigate(Screen.Setup(screen.address, screen.name, SetupMode.AnonymousAutomatic)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Set up without a Meta account") }
                FilledTonalButton(
                    onClick = { viewModel.navigate(Screen.Setup(screen.address, screen.name, SetupMode.LoggedInAutomatic)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Set up with account tokens") }
            }

            SectionCard {
                Text("Remote control", style = MaterialTheme.typography.titleLarge)
                SupportingText(
                    "Control the headset from this phone like a controller: buttons, thumbsticks, a pointer you aim by moving the phone, and a keyboard. This phone and the headset must be on the same Wi-Fi network.",
                )
                FilledTonalButton(
                    onClick = { viewModel.navigate(Screen.Remote(screen.address, screen.name)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Gamepad, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Open remote")
                }
            }

            SectionCard {
                Text("Developer", style = MaterialTheme.typography.titleLarge)
                SwitchRow(
                    title = "Developer mode",
                    subtitle = "USB debugging, for sideloading and ADB",
                    checked = controls.developerAccess,
                    enabled = true,
                    onCheckedChange = viewModel::setDeveloperAccess,
                    icon = Icons.Rounded.DeveloperMode,
                )
                if (viewModel.modernFirmware) {
                    if (!controls.developerAccess) {
                        SupportingText(
                            "On this firmware the headset only accepts this switch while it is online, up to date and signed in to a registered developer account. Force USB ADB below does not need any of that.",
                        )
                    }
                } else if (!controls.developerAccess && stage != null && !stage.pastUpdateCheck) {
                    SupportingText(
                        "The headset keeps this locked until its first-time setup has passed the update check. Run automatic setup first, or use Force USB ADB below.",
                    )
                }
                SwitchRow(
                    title = "File transfer",
                    subtitle = "Show the headset's storage on a computer over USB (MTP)",
                    checked = controls.mtpEnabled == true,
                    enabled = true,
                    onCheckedChange = viewModel::setMtp,
                    icon = Icons.Rounded.Usb,
                )
            }

            SectionCard {
                Text("Wireless ADB", style = MaterialTheme.typography.titleLarge)
                SupportingText(
                    "Connect a computer over Wi-Fi without a cable. The headset and the computer have to be on the same network. Run the pair command first, then the connect command.",
                )
                OutlinedButton(
                    onClick = { viewModel.loadAdbPairing() },
                    enabled = !viewModel.adbPairingBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Cable, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (viewModel.adbPairingBusy && viewModel.adbPairing == null) "Starting…" else "Get pairing commands")
                }
                viewModel.adbPairing?.let { pairing ->
                    val copied = { viewModel.snackbar = "Copied" }
                    CopyableCommand(pairing.pairCommand, copied)
                    pairing.connectCommand?.let { CopyableCommand(it, copied) }
                }
                if (viewModel.adbPortSearching) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        SupportingText("Finding the port for the connect command…")
                    }
                }
                viewModel.adbPortNote?.let { SupportingText(it) }
            }

            SectionCard {
                Text("Force USB ADB", style = MaterialTheme.typography.titleLarge)
                SupportingText(
                    "Turns on USB debugging through wireless debugging, for when the Developer mode switch is refused or gets switched back off. This phone and the headset must be on the same Wi-Fi network. A computer the headset has not seen before still has to be allowed on the headset or paired with Wireless ADB.",
                )
                Button(
                    onClick = { viewModel.forceUsbAdb() },
                    enabled = !viewModel.forceUsbBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Usb, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (viewModel.forceUsbBusy) "Working…" else "Force USB ADB")
                }
                viewModel.forceUsbMessage?.let { SupportingText(it) }
            }

            SectionCard {
                Text("System", style = MaterialTheme.typography.titleLarge)
                SwitchRow(
                    title = "Block system updates",
                    subtitle = when {
                        viewModel.modernFirmware && controls.otaEnabled == false ->
                            "Updates are off. This firmware does not let a phone change that."
                        viewModel.modernFirmware ->
                            "This firmware does not let a phone turn updates off"
                        controls.otaEnabled == false -> "The headset stays on its current firmware"
                        controls.otaEnabled == true -> "The headset downloads updates when it is online"
                        else -> "Could not read this setting"
                    },
                    checked = controls.otaEnabled == false,
                    enabled = !viewModel.modernFirmware,
                    onCheckedChange = viewModel::setHeadsetUpdatesBlocked,
                    icon = Icons.Rounded.SystemUpdate,
                )
                SwitchRow(
                    title = "Send crash reports",
                    subtitle = "Lets the headset upload crash reports to Meta",
                    checked = controls.crashReportsEnabled == true,
                    enabled = true,
                    onCheckedChange = viewModel::setCrashReports,
                    icon = Icons.Rounded.BugReport,
                )
            }

            SectionCard {
                Text("Network & security", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(
                    onClick = { viewModel.navigate(Screen.Wifi(screen.address, screen.name)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Wifi, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Wi-Fi")
                }
                OutlinedButton(onClick = { showPinDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Lock, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (viewModel.devicePinStatus?.pinSet == true) "Change headset PIN" else "Set headset PIN")
                }
                if (viewModel.devicePinStatus?.pinSet == true) {
                    OutlinedButton(onClick = { viewModel.removeDevicePin() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Remove headset PIN")
                    }
                }
            }

            SectionCard {
                Text("Headset", style = MaterialTheme.typography.titleLarge)
                InfoRow("Setup stage", stage?.label ?: "Unknown")
                InfoRow(
                    "Account",
                    when {
                        status == null -> "Unknown"
                        status.horizonLoggedIn == true && status.horizonMetaLoggedIn == true -> "Signed in"
                        status.horizonLoggedIn == true || status.horizonMetaLoggedIn == true -> "Incomplete"
                        else -> "None"
                    },
                )
                InfoRow(
                    "Wi-Fi",
                    when {
                        status?.wifiConnected != true -> "Not connected"
                        else -> viewModel.wifiStatus?.currentNetwork?.ssid?.takeIf { it.isNotBlank() } ?: "Connected"
                    },
                )
                status?.wifiIpAddress?.takeIf { it.isNotBlank() }?.let { InfoRow("IP address", it) }
                status?.serial?.takeIf { it.isNotBlank() }?.let { InfoRow("Serial", it) }
                viewModel.firmwareBuild?.let { InfoRow("Build", it) }
                OutlinedButton(onClick = { viewModel.refreshControls() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Refresh")
                }
                if (viewModel.modernFirmware && viewModel.headsetPaired) {
                    OutlinedButton(onClick = { viewModel.restartHeadset() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Restart headset")
                    }
                }
                OutlinedButton(
                    onClick = { showWipeDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Factory reset headset")
                }
            }
        }
    }

    if (showPinDialog) {
        PinDialog(
            pinSet = viewModel.devicePinStatus?.pinSet == true,
            problemFor = viewModel::pinProblem,
            onConfirm = { newPin, oldPin ->
                viewModel.setDevicePin(newPin, oldPin)
                showPinDialog = false
            },
            onDismiss = { showPinDialog = false },
        )
    }

    if (showWipeDialog) {
        AlertDialog(
            onDismissRequest = { showWipeDialog = false },
            title = { Text("Factory reset headset?") },
            text = { Text("This erases everything on the headset and returns it to its welcome screen. It cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showWipeDialog = false
                        viewModel.factoryReset()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Erase headset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PinDialog(
    pinSet: Boolean,
    problemFor: (String) -> String?,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var newPin by remember { mutableStateOf("") }
    var oldPin by remember { mutableStateOf("") }
    val problem = if (newPin.isEmpty()) null else problemFor(newPin)
    val digits = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (pinSet) "Change headset PIN" else "Set headset PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "The headset locks as soon as the PIN is saved. You then type the PIN inside the headset, which needs a controller.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (pinSet) {
                    OutlinedTextField(
                        value = oldPin,
                        onValueChange = { oldPin = it },
                        label = { Text("Current PIN") },
                        singleLine = true,
                        keyboardOptions = digits,
                    )
                }
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it },
                    label = { Text("New PIN") },
                    singleLine = true,
                    isError = problem != null,
                    supportingText = problem?.let { message -> { Text(message) } },
                    keyboardOptions = digits,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(newPin, oldPin) },
                enabled = newPin.isNotEmpty() && problem == null,
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun DeviceHeader(viewModel: MainViewModel) {
    val status = viewModel.deviceStatus
    SectionCard(container = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            HeadsetThumbnail(model = viewModel.model, size = 84)
            Column(modifier = Modifier.weight(1f)) {
                Text(viewModel.model.displayName, style = MaterialTheme.typography.titleLarge)
                viewModel.firmwareLabel?.let { SupportingText("Firmware $it") }
                status?.batteryLevel?.let { SupportingText("Battery $it%") }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (viewModel.modernFirmware) StatusChip("Paired", viewModel.headsetPaired)
            StatusChip("Wi-Fi", status?.wifiConnected == true)
            StatusChip("Setup done", status?.nuxCompleted == true)
            StatusChip("Developer mode", viewModel.controls.developerAccess)
            StatusChip("Updates blocked", viewModel.controls.otaEnabled == false)
        }
    }
}

@Composable
private fun StatusChip(label: String, active: Boolean) {
    AssistChip(
        onClick = {},
        enabled = false,
        label = { Text(label) },
        colors = AssistChipDefaults.assistChipColors(
            disabledContainerColor = if (active) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            },
            disabledLabelColor = if (active) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        ),
    )
}
