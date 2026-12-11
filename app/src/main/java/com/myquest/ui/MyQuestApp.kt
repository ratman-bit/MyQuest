package com.myquest.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.myquest.protocol.client.ConnectionState
import com.myquest.ui.screens.CredentialsScreen
import com.myquest.ui.screens.DeviceScreen
import com.myquest.ui.screens.HeadsetsScreen
import com.myquest.ui.screens.RemoteScreen
import com.myquest.ui.screens.ScanScreen
import com.myquest.ui.screens.SettingsScreen
import com.myquest.ui.screens.SetupScreen
import com.myquest.ui.screens.WifiScreen
import com.myquest.ui.theme.MyQuestTheme

private const val LONG_MESSAGE_LENGTH = 60

@Composable
fun MyQuestApp(viewModel: MainViewModel) {
    val dynamicColor by viewModel.dynamicColor.collectAsState()
    val connection by viewModel.connectionState.collectAsState()

    MyQuestTheme(dynamicColor = dynamicColor) {
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(viewModel.snackbar) {
            viewModel.snackbar?.let {
                snackbarHostState.showSnackbar(
                    message = it,
                    withDismissAction = it.length > LONG_MESSAGE_LENGTH,
                    duration = if (it.length > LONG_MESSAGE_LENGTH) SnackbarDuration.Long else SnackbarDuration.Short,
                )
                viewModel.dismissSnackbar()
            }
        }

        BackHandler(enabled = viewModel.backStack.size > 1) { viewModel.back() }

        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { padding ->
                Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                    LinkBanner(connection, onReconnect = viewModel::reconnect, onClose = viewModel::closeHeadset)
                    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        when (val screen = viewModel.currentScreen) {
                            Screen.Home -> HeadsetsScreen(viewModel)
                            Screen.Scan -> ScanScreen(viewModel)
                            is Screen.Device -> DeviceScreen(viewModel, screen)
                            is Screen.Setup -> SetupScreen(viewModel, screen)
                            is Screen.Credentials -> CredentialsScreen(viewModel, screen)
                            is Screen.Wifi -> WifiScreen(viewModel, screen)
                            is Screen.Remote -> RemoteScreen(viewModel, screen)
                            Screen.Settings -> SettingsScreen(viewModel)
                        }
                    }
                }
            }
        }

        viewModel.notice?.let { notice ->
            AlertDialog(
                onDismissRequest = viewModel::dismissNotice,
                title = { Text(notice.title) },
                text = { Text(notice.text) },
                confirmButton = {
                    TextButton(onClick = viewModel::dismissNotice) { Text("OK") }
                },
                dismissButton = if (notice.actionLabel != null && notice.action != null) {
                    {
                        TextButton(onClick = {
                            viewModel.dismissNotice()
                            notice.action.invoke()
                        }) { Text(notice.actionLabel) }
                    }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun LinkBanner(state: ConnectionState, onReconnect: () -> Unit, onClose: () -> Unit) {
    val reconnecting = state is ConnectionState.Reconnecting
    val lost = state is ConnectionState.Lost
    AnimatedVisibility(visible = reconnecting || lost) {
        Surface(
            color = if (lost) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = if (lost) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!lost) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                    Text(
                        if (lost) {
                            "The headset disconnected. Wake it up and keep the phone close."
                        } else {
                            "Bluetooth link dropped. Reconnecting to the headset…"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onClose) { Text("Close headset") }
                    if (lost) {
                        TextButton(onClick = onReconnect) { Text("Reconnect") }
                    }
                }
            }
        }
    }
}
