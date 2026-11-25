@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.myquest.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myquest.protocol.profile.QuestModel
import com.myquest.ui.MainViewModel
import com.myquest.ui.Screen
import com.myquest.ui.components.HeadsetThumbnail

@Composable
fun HeadsetsScreen(viewModel: MainViewModel) {
    val saved by viewModel.savedHeadsets.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 12.dp, top = 24.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("MyQuest", style = MaterialTheme.typography.displaySmall)
                    Text(
                        "Set up and manage your headsets",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { viewModel.navigate(Screen.Settings) }) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                }
            }

            if (saved.isEmpty()) {
                EmptyHeadsets(modifier = Modifier.weight(1f))
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(saved, key = { it.address }) { headset ->
                        SavedHeadsetCard(
                            name = headset.name ?: headset.model,
                            model = runCatching { QuestModel.valueOf(headset.model) }.getOrDefault(QuestModel.Unknown),
                            firmwareLabel = headset.firmwareLabel,
                            onConnect = { viewModel.connect(headset.address, headset.name) },
                            onCredentials = { viewModel.navigate(Screen.Credentials(headset.address, headset.name)) },
                            onForget = { viewModel.forget(headset.address) },
                        )
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                viewModel.navigate(Screen.Scan)
                viewModel.startScan()
            },
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text("Scan") },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(24.dp),
        )
    }
}

@Composable
private fun SavedHeadsetCard(
    name: String,
    model: QuestModel,
    firmwareLabel: String?,
    onConnect: () -> Unit,
    onCredentials: () -> Unit,
    onForget: () -> Unit,
) {
    ElevatedCard(
        onClick = onConnect,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            HeadsetThumbnail(model = model, size = 68)
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(
                    model.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (firmwareLabel != null) {
                    Text(
                        "Firmware $firmwareLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = onCredentials) { Text("Keys") }
                TextButton(onClick = onForget) { Text("Forget") }
            }
}
    }
}

@Composable
private fun EmptyHeadsets(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        HeadsetThumbnail(model = QuestModel.Unknown, size = 128)
        Spacer(Modifier.height(24.dp))
        Text(
            "No headsets yet",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Scan to find a nearby Quest and start setup.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Icon(
            Icons.Rounded.Bluetooth,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}
