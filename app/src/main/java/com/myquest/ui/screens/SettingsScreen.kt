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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.myquest.BuildConfig
import com.myquest.ui.MainViewModel
import com.myquest.ui.components.InfoRow
import com.myquest.ui.components.SectionCard
import com.myquest.ui.components.SupportingText
import com.myquest.ui.components.SwitchRow

@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val onlyQuests by viewModel.scanOnlyQuests.collectAsState()
    val dynamicColor by viewModel.dynamicColor.collectAsState()
    val linkBySerial by viewModel.linkBySerial.collectAsState()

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
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard {
                Text("Scanning", style = MaterialTheme.typography.titleLarge)
                SwitchRow(
                    title = "Only show Quest headsets",
                    subtitle = "Filter out other Bluetooth devices",
                    checked = onlyQuests,
                    enabled = true,
                    onCheckedChange = viewModel::setScanOnlyQuests,
                )
            }

            SectionCard {
                Text("Saved headsets", style = MaterialTheme.typography.titleLarge)
                SwitchRow(
                    title = "Link by serial number",
                    subtitle = "When a saved headset shows up under a new Bluetooth address, recognise it and reuse its saved key",
                    checked = linkBySerial,
                    enabled = true,
                    onCheckedChange = viewModel::setLinkBySerial,
                )
            }

            SectionCard {
                Text("Appearance", style = MaterialTheme.typography.titleLarge)
                SwitchRow(
                    title = "Dynamic color",
                    subtitle = "Match your wallpaper on Android 12+",
                    checked = dynamicColor,
                    enabled = true,
                    onCheckedChange = viewModel::setDynamicColor,
                )
            }

            SectionCard {
                Text("About", style = MaterialTheme.typography.titleLarge)
                InfoRow("Version", BuildConfig.VERSION_NAME)
                InfoRow("Made by", "ratman-bit")
                InfoRow("License", "Apache-2.0")
                SupportingText(
                    "MyQuest is an independent project and is not affiliated with or endorsed by Meta. Meta Quest and Oculus are trademarks of Meta Platforms, Inc.",
                )
            }

            SectionCard {
                Text("Open-source software", style = MaterialTheme.typography.titleLarge)
                InfoRow("AndroidX, Jetpack Compose, Kotlin", "Apache-2.0")
                InfoRow("libadb-android, Conscrypt, Okio", "Apache-2.0")
                InfoRow("spake2-java", "LGPL-3.0")
                InfoRow("Bouncy Castle", "MIT")
                InfoRow("TweetNaCl", "Public domain")
                SupportingText(
                    "Full notices and license texts are in THIRD_PARTY_NOTICES.md at github.com/ratman-bit/MyQuest.",
                )
            }
        }
    }
}
