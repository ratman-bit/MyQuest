@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.myquest.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.myquest.protocol.proto.WifiNetworkMessage
import com.myquest.ui.MainViewModel
import com.myquest.ui.Screen
import com.myquest.ui.components.InfoRow
import com.myquest.ui.components.SectionCard

@Composable
fun WifiScreen(viewModel: MainViewModel, screen: Screen.Wifi) {
    var passwordFor by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(screen.address) { viewModel.refreshWifi() }

    val status = viewModel.wifiStatus

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { viewModel.back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("Wi-Fi", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            if (viewModel.wifiBusy) {
                CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp), strokeWidth = 2.dp)
            }
        }

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Wi-Fi", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Switch(
                        checked = status?.enabled == true,
                        onCheckedChange = viewModel::setWifiEnabled,
                    )
                }
                status?.currentNetwork?.ssid?.let { InfoRow("Connected", it) }
                status?.reachability?.let { InfoRow("Reachability", reachabilityLabel(it)) }
            }

            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Networks", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { viewModel.scanWifi() }) { Text("Scan") }
                }
                if (viewModel.wifiNetworks.isEmpty()) {
                    Text(
                        "Tap scan to list nearby networks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    viewModel.wifiNetworks.forEach { network ->
                        NetworkRow(network) { network.ssid?.let { passwordFor = it } }
                    }
                }
            }

            val stored = status?.storedNetworks.orEmpty()
            if (stored.isNotEmpty()) {
                SectionCard {
                    Text("Saved networks", style = MaterialTheme.typography.titleLarge)
                    stored.forEach { network ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(network.ssid ?: "Unknown", modifier = Modifier.weight(1f))
                            TextButton(onClick = { network.ssid?.let { viewModel.connectStoredWifi(it) } }) {
                                Text("Connect")
                            }
                            TextButton(onClick = { viewModel.forgetWifi(network) }) { Text("Forget") }
                        }
                    }
                }
            }
        }
    }

    passwordFor?.let { ssid ->
        var password by remember(ssid) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { passwordFor = null },
            title = { Text(ssid) },
            text = {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.connectWifi(ssid, password)
                    passwordFor = null
                }) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = { passwordFor = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun NetworkRow(network: WifiNetworkMessage, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(
            network.ssid ?: "Hidden network",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        )
        network.signalLevel?.let {
            Text("$it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun reachabilityLabel(code: Int): String = when (code) {
    0 -> "Unknown"
    1 -> "Not reachable"
    2 -> "Reachable"
    else -> "Code $code"
}
