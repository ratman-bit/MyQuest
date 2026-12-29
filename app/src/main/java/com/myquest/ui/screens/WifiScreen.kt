@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.myquest.ui.screens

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.myquest.protocol.command.WifiReachability
import com.myquest.ui.MainViewModel
import com.myquest.ui.Screen
import com.myquest.ui.components.InfoRow
import com.myquest.ui.components.SectionCard
import com.myquest.ui.components.WifiNetworksCard

@Composable
fun WifiScreen(viewModel: MainViewModel, screen: Screen.Wifi) {
    var blockUpdates by remember { mutableStateOf(true) }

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
                if (!viewModel.modernFirmware) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Turn off system updates before connecting",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = blockUpdates, onCheckedChange = { blockUpdates = it })
                    }
                }
            }

            WifiNetworksCard(viewModel, blockUpdatesFirst = blockUpdates && !viewModel.modernFirmware)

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
}

private fun reachabilityLabel(code: Int): String = when (code) {
    WifiReachability.OK -> "Online"
    WifiReachability.SERVERS_UNREACHABLE -> "Meta servers unreachable"
    WifiReachability.INTERNET_UNREACHABLE -> "No internet"
    WifiReachability.ROUTER_UNREACHABLE -> "Router unreachable"
    else -> "Code $code"
}
