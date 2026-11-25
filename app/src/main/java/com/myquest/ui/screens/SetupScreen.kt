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
import androidx.compose.runtime.Composable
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
    var disableGuardian by remember { mutableStateOf(true) }
    var writeDeviceKey by remember { mutableStateOf(anonymous) }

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
                if (anonymous) {
                    Text("Anonymous", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Completes setup without a real account and drops straight into the OS.",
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
                } else {
                    Text("Account", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Provide your access tokens and user ids.",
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
                        label = { Text("Oculus user id (optional)") },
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

            SectionCard {
                Text("Options", style = MaterialTheme.typography.titleLarge)
                OptionToggle("Disable guardian", disableGuardian) { disableGuardian = it }
                OptionToggle("Write device key", writeDeviceKey) { writeDeviceKey = it }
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
                            disableGuardian = disableGuardian,
                            writeDeviceKey = writeDeviceKey,
                        )
                        viewModel.runSetup(screen.mode, options)
                    }
                },
                enabled = !viewModel.setupRunning,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (viewModel.setupRunning) "Running…" else "Start setup")
            }

            if (viewModel.setupEvents.isNotEmpty()) {
                SetupProgress(viewModel)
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
            false -> Text("Finished with some steps skipped or failed", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            null -> Unit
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
            is SetupEvent.Completed -> Unit
        }
    }
    return map.values.toList()
}
