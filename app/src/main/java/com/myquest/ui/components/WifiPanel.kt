package com.myquest.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import com.myquest.protocol.command.WifiAuth
import com.myquest.protocol.proto.WifiNetworkMessage
import com.myquest.ui.MainViewModel

@Composable
fun WifiNetworksCard(viewModel: MainViewModel, blockUpdatesFirst: Boolean) {
    var selected by remember { mutableStateOf<WifiNetworkMessage?>(null) }
    val connecting = viewModel.wifiConnecting
    val networks = remember(viewModel.wifiNetworks) {
        viewModel.wifiNetworks
            .filter { !it.ssid.isNullOrBlank() }
            .groupBy { it.ssid }
            .map { (_, same) -> same.maxBy { it.signalLevel ?: Int.MIN_VALUE } }
            .sortedWith(compareByDescending<WifiNetworkMessage> { it.signalLevel ?: Int.MIN_VALUE }.thenBy { it.ssid })
    }

    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Networks", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (viewModel.wifiBusy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }
            OutlinedButton(
                onClick = { viewModel.scanWifi() },
                enabled = !viewModel.wifiBusy && connecting == null,
            ) { Text("Scan") }
        }
        if (connecting != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Connecting the headset to $connecting…", style = MaterialTheme.typography.bodyMedium)
            }
        }
        viewModel.wifiMessage?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (networks.isEmpty()) {
            Text(
                "Tap scan to list the networks the headset can see.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            networks.forEach { network ->
                NetworkRow(network, enabled = connecting == null) { selected = network }
            }
        }
    }

    selected?.let { network ->
        val ssid = network.ssid.orEmpty()
        val open = network.capabilities.isNotEmpty() && network.capabilities.all { it == WifiAuth.NONE }
        var password by remember(ssid) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(ssid) },
            text = {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(if (open) "Password (leave empty if open)" else "Password") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.connectWifi(network, password, blockUpdatesFirst)
                    selected = null
                }) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = { selected = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun NetworkRow(network: WifiNetworkMessage, enabled: Boolean, onClick: () -> Unit) {
    val secured = network.capabilities.any { it != WifiAuth.NONE }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Rounded.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(
            network.ssid.orEmpty(),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        if (secured) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = "Secured",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        network.signalLevel?.let {
            Text("$it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
