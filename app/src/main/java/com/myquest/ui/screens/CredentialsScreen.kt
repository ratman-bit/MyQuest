@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.myquest.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.myquest.ui.MainViewModel
import com.myquest.ui.Screen
import com.myquest.ui.components.SectionCard

@Composable
fun CredentialsScreen(viewModel: MainViewModel, screen: Screen.Credentials) {
    var keyHex by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }

    LaunchedEffect(screen.address) {
        viewModel.storedHeadset(screen.address)?.let {
            keyHex = it.deviceKeyHex
            pin = it.devicePin ?: ""
        }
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
            Text("Keys & PIN", style = MaterialTheme.typography.headlineSmall)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard {
                Text("Device key", style = MaterialTheme.typography.titleLarge)
                Text(
                    "The secret this phone uses to prove itself to the headset. MyQuest creates one automatically during setup; change it only to use a key from another device. Keep it safe: without it the headset has to be factory reset to pair again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = keyHex,
                    onValueChange = { keyHex = it.filter { c -> !c.isWhitespace() } },
                    label = { Text("Device key (hex)") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = { keyHex = viewModel.generateDeviceKeyHex() }) {
                    Icon(Icons.Rounded.Casino, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Generate new key")
                }
            }

            SectionCard {
                Text("Headset PIN", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Only needed when the headset is locked with a PIN.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text("Headset PIN (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Button(
                onClick = { viewModel.connectWithCredentials(screen.address, screen.name, keyHex, pin) },
                enabled = !viewModel.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (viewModel.busy) "Connecting…" else "Save and connect") }

            OutlinedButton(
                onClick = { viewModel.saveCredentials(screen.address, screen.name, keyHex, pin) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save only") }
        }
    }
}
