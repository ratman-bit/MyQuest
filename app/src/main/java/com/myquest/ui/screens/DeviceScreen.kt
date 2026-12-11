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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Adb
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.myquest.protocol.setup.SetupMode
import com.myquest.ui.MainViewModel
import com.myquest.ui.Screen
import com.myquest.ui.components.HeadsetThumbnail
import com.myquest.ui.components.InfoRow
import com.myquest.ui.components.SectionCard
import com.myquest.ui.components.SwitchRow

@Composable
fun DeviceScreen(viewModel: MainViewModel, screen: Screen.Device) {
    val status = viewModel.deviceStatus
    val controls = viewModel.controls
    var showPinDialog by remember { mutableStateOf(false) }
    var showWipeDialog by remember { mutableStateOf(false) }

    LaunchedEffect(screen.address) { viewModel.refreshPinStatus() }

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
                Text(
                    "Finish setup and skip the new-user experience.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { viewModel.navigate(Screen.Setup(screen.address, screen.name, SetupMode.AnonymousAutomatic)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Anonymous setup") }
                FilledTonalButton(
                    onClick = { viewModel.navigate(Screen.Setup(screen.address, screen.name, SetupMode.LoggedInAutomatic)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Logged-in setup") }
            }

            SectionCard {
                Text("Developer", style = MaterialTheme.typography.titleLarge)
                SwitchRow(
                    title = "Developer mode",
                    subtitle = "Allow sideloading and ADB",
                    checked = controls.developerMode == true,
                    enabled = true,
                    onCheckedChange = viewModel::setDeveloperMode,
                    icon = Icons.Rounded.DeveloperMode,
                )
                SwitchRow(
                    title = "ADB",
                    subtitle = "Android Debug Bridge over USB",
                    checked = controls.adbEnabled == true,
                    enabled = true,
                    onCheckedChange = viewModel::setAdb,
                    icon = Icons.Rounded.Adb,
                )
                SwitchRow(
                    title = "MTP",
                    subtitle = "File transfer over USB",
                    checked = controls.mtpEnabled == true,
                    enabled = true,
                    onCheckedChange = viewModel::setMtp,
                    icon = Icons.Rounded.Usb,
                )
            }

            SectionCard {
                Text("Wireless ADB", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Pair over Wi-Fi, then connect with adb.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { viewModel.loadAdbPairing() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Cable, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Get pairing details")
                }
                viewModel.adbPairing?.let { pairing ->
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MonoCommand(pairing.pairCommand)
                            pairing.connectCommand?.let { MonoCommand(it) }
                        }
                    }
                }
                viewModel.adbConnect?.connectCommand?.let { connect ->
                    SelectionContainer { MonoCommand(connect) }
                }
            }

            SectionCard {
                Text("Force USB ADB", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Turns on USB debugging through wireless debugging, for when the ADB switch above is refused or gets switched back off. This phone and the headset must be on the same Wi-Fi network. A computer the headset has not seen before still has to be allowed on the headset or paired with Wireless ADB.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                viewModel.forceUsbMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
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
                    Text(if (viewModel.devicePinStatus?.pinSet == true) "Change device PIN" else "Set device PIN")
                }
                if (viewModel.devicePinStatus?.pinSet == true) {
                    OutlinedButton(onClick = { viewModel.removeDevicePin() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Remove device PIN")
                    }
                }
            }

            SectionCard {
                Text("Device", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(onClick = { viewModel.refreshControls() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Refresh status")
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
                status?.serial?.let { InfoRow("Serial", it) }
                status?.wifiIpAddress?.let { InfoRow("IP address", it) }
            }
        }
    }

    if (showPinDialog) {
        PinDialog(
            pinSet = viewModel.devicePinStatus?.pinSet == true,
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
            text = { Text("This erases all data on the headset and returns it to out-of-box setup. This cannot be undone.") },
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
private fun PinDialog(pinSet: Boolean, onConfirm: (String, String) -> Unit, onDismiss: () -> Unit) {
    var newPin by remember { mutableStateOf("") }
    var oldPin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (pinSet) "Change device PIN" else "Set device PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pinSet) {
                    OutlinedTextField(
                        value = oldPin,
                        onValueChange = { oldPin = it },
                        label = { Text("Current PIN") },
                        singleLine = true,
                    )
                }
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it },
                    label = { Text("New PIN") },
                    singleLine = true,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(newPin, oldPin) }) { Text("Save") } },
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
                viewModel.firmwareLabel?.let {
                    Text(
                        "Firmware $it",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                status?.batteryLevel?.let {
                    Text(
                        "Battery $it%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip("Wi-Fi", status?.wifiConnected == true)
            StatusChip("Setup done", status?.nuxCompleted == true)
            StatusChip("Dev mode", viewModel.controls.developerMode == true)
            StatusChip("ADB", viewModel.controls.adbEnabled == true)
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

@Composable
private fun MonoCommand(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    )
}
