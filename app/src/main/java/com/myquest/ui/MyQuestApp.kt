package com.myquest.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.myquest.ui.screens.CredentialsScreen
import com.myquest.ui.screens.DeviceScreen
import com.myquest.ui.screens.HeadsetsScreen
import com.myquest.ui.screens.ScanScreen
import com.myquest.ui.screens.SettingsScreen
import com.myquest.ui.screens.SetupScreen
import com.myquest.ui.screens.WifiScreen
import com.myquest.ui.theme.MyQuestTheme

@Composable
fun MyQuestApp(viewModel: MainViewModel) {
    val dynamicColor by viewModel.dynamicColor.collectAsState()

    MyQuestTheme(dynamicColor = dynamicColor) {
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(viewModel.snackbar) {
            viewModel.snackbar?.let {
                snackbarHostState.showSnackbar(it)
                viewModel.dismissSnackbar()
            }
        }

        BackHandler(enabled = viewModel.backStack.size > 1) { viewModel.back() }

        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                    when (val screen = viewModel.currentScreen) {
                        Screen.Home -> HeadsetsScreen(viewModel)
                        Screen.Scan -> ScanScreen(viewModel)
                        is Screen.Device -> DeviceScreen(viewModel, screen)
                        is Screen.Setup -> SetupScreen(viewModel, screen)
                        is Screen.Credentials -> CredentialsScreen(viewModel, screen)
                        is Screen.Wifi -> WifiScreen(viewModel, screen)
                        Screen.Settings -> SettingsScreen(viewModel)
                    }
                }
            }
        }
    }
}
