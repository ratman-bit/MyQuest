@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.myquest.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardBackspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.KeyboardTab
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PanoramaFishEye
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.ScreenRotationAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.myquest.data.remote.HeadsetRemote
import com.myquest.data.remote.KeyboardKey
import com.myquest.data.remote.MouseButton
import com.myquest.data.remote.RemoteButton
import com.myquest.data.remote.Stick
import com.myquest.ui.MainViewModel
import com.myquest.ui.Screen
import com.myquest.ui.components.Joystick
import com.myquest.ui.components.MotionPointerEffect
import com.myquest.ui.components.PadButton
import com.myquest.ui.components.SectionCard
import com.myquest.ui.components.SupportingText
import com.myquest.ui.components.SwitchRow
import com.myquest.ui.components.Touchpad
import com.myquest.ui.components.hasGyroscope

private const val TOUCHPAD_GAIN = 1.6f
private val SPEED_RANGE = 0.3f..3f

private enum class RemoteTab(val label: String, val icon: ImageVector) {
    Controller("Controller", Icons.Rounded.Gamepad),
    Touchpad("Touchpad", Icons.Rounded.TouchApp),
    Keyboard("Keyboard", Icons.Rounded.Keyboard),
}

@Composable
fun RemoteScreen(viewModel: MainViewModel, screen: Screen.Remote) {
    val remote = viewModel.remote
    val view = LocalView.current

    LaunchedEffect(screen.address) {
        if (viewModel.remote == null && viewModel.remoteProblem == null) viewModel.startRemote()
    }

    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { viewModel.back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Remote", style = MaterialTheme.typography.headlineSmall)
                Text(
                    when {
                        remote != null -> "Connected to ${screen.name ?: viewModel.model.displayName}"
                        viewModel.remoteBusy -> "Connecting…"
                        else -> "Not connected"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (remote != null) {
                IconButton(onClick = { viewModel.stopRemote() }) {
                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = "Disconnect remote")
                }
            }
        }

        if (remote == null) {
            RemoteConnectPanel(viewModel)
        } else {
            RemotePanels(viewModel, remote)
        }
    }
}

@Composable
private fun RemoteConnectPanel(viewModel: MainViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionCard {
            Text("Use this phone as a controller", style = MaterialTheme.typography.titleLarge)
            SupportingText(
                "Buttons, thumbsticks, triggers, a touchpad pointer and a keyboard. Aim by moving the phone, or drag on the touchpad. The headset sees a gamepad, a mouse and a keyboard, so it works without real controllers.",
            )
            SupportingText(
                "It runs over wireless debugging: this phone and the headset must be on the same Wi-Fi network. The first connection pairs this phone with the headset.",
            )
            if (viewModel.remoteBusy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    SupportingText(viewModel.remoteStage ?: "Connecting…")
                }
            } else {
                viewModel.remoteProblem?.let { SupportingText(it, color = MaterialTheme.colorScheme.error) }
                Button(onClick = { viewModel.startRemote() }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (viewModel.remoteProblem != null) "Try again" else "Connect remote")
                }
            }
        }
    }
}

@Composable
private fun RemotePanels(viewModel: MainViewModel, remote: HeadsetRemote) {
    var tab by rememberSaveable { mutableStateOf(RemoteTab.Controller) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            RemoteTab.entries.forEachIndexed { index, entry ->
                SegmentedButton(
                    selected = tab == entry,
                    onClick = { tab = entry },
                    shape = SegmentedButtonDefaults.itemShape(index, RemoteTab.entries.size),
                    icon = { Icon(entry.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text(entry.label) },
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when (tab) {
                RemoteTab.Controller -> ControllerPanel(viewModel, remote)
                RemoteTab.Touchpad -> TouchpadPanel(viewModel, remote)
                RemoteTab.Keyboard -> KeyboardPanel(viewModel, remote)
            }
        }
    }
}

@Composable
private fun ControllerPanel(viewModel: MainViewModel, remote: HeadsetRemote) {
    val context = LocalContext.current
    val gyroscope = remember { hasGyroscope(context) }
    var pointWithPhone by rememberSaveable { mutableStateOf(false) }
    val savedSpeed by viewModel.motionSpeed.collectAsState()
    var speed by remember(savedSpeed) { mutableFloatStateOf(savedSpeed) }
    val aiming = pointWithPhone && gyroscope

    MotionPointerEffect(enabled = aiming, speed = speed) { dx, dy -> remote.move(dx, dy) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (gyroscope) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    SwitchRow(
                        title = "Point with this phone",
                        subtitle = "Move the phone to aim. The right trigger clicks.",
                        checked = pointWithPhone,
                        enabled = true,
                        onCheckedChange = { pointWithPhone = it },
                        icon = Icons.Rounded.ScreenRotationAlt,
                    )
                    if (pointWithPhone) {
                        SpeedSlider("Aim speed", speed, onChange = { speed = it }, onDone = { viewModel.setMotionSpeed(speed) })
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ControllerHalf(
                title = "Left",
                trigger = { remote.press(RemoteButton.LeftTrigger, it) },
                grip = { remote.press(RemoteButton.LeftGrip, it) },
                stick = { x, y -> remote.stick(Stick.Left, x, y) },
                lower = "X" to { down: Boolean -> remote.press(RemoteButton.X, down) },
                upper = "Y" to { down: Boolean -> remote.press(RemoteButton.Y, down) },
                system = { down -> remote.press(RemoteButton.Menu, down) },
                systemLabel = "Menu",
                systemIcon = Icons.Rounded.Menu,
                modifier = Modifier.weight(1f),
            )
            ControllerHalf(
                title = "Right",
                trigger = { down ->
                    if (aiming) remote.mouseButton(MouseButton.Left, down) else remote.press(RemoteButton.RightTrigger, down)
                },
                grip = { remote.press(RemoteButton.RightGrip, it) },
                stick = { x, y -> remote.stick(Stick.Right, x, y) },
                lower = "A" to { down: Boolean -> remote.press(RemoteButton.A, down) },
                upper = "B" to { down: Boolean -> remote.press(RemoteButton.B, down) },
                system = { down -> if (down) remote.pressMeta() },
                systemLabel = "Meta",
                systemIcon = Icons.Rounded.PanoramaFishEye,
                modifier = Modifier.weight(1f),
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PadButton(
                label = "Back",
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                showLabel = true,
                round = false,
                onPress = { remote.press(RemoteButton.Back, it) },
                modifier = Modifier.weight(1f).height(56.dp),
            )
            PadButton(
                label = "Volume down",
                icon = Icons.AutoMirrored.Rounded.VolumeDown,
                round = false,
                onPress = { remote.press(RemoteButton.VolumeDown, it) },
                modifier = Modifier.weight(1f).height(56.dp),
            )
            PadButton(
                label = "Volume up",
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                round = false,
                onPress = { remote.press(RemoteButton.VolumeUp, it) },
                modifier = Modifier.weight(1f).height(56.dp),
            )
        }

        SupportingText(
            "The headset treats this as a gamepad: look at something and press A to select, B to go back. Meta opens the menu. Games that support gamepads get every button and both sticks.",
        )
    }
}

@Composable
private fun ControllerHalf(
    title: String,
    trigger: (Boolean) -> Unit,
    grip: (Boolean) -> Unit,
    stick: (Float, Float) -> Unit,
    lower: Pair<String, (Boolean) -> Unit>,
    upper: Pair<String, (Boolean) -> Unit>,
    system: (Boolean) -> Unit,
    systemLabel: String,
    systemIcon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PadButton(
                label = "Trigger",
                round = false,
                container = MaterialTheme.colorScheme.tertiaryContainer,
                content = MaterialTheme.colorScheme.onTertiaryContainer,
                onPress = trigger,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            )
            PadButton(
                label = "Grip",
                round = false,
                onPress = grip,
                modifier = Modifier.fillMaxWidth().height(44.dp),
            )
            Joystick(onMove = stick)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PadButton(label = lower.first, onPress = lower.second, modifier = Modifier.size(58.dp))
                PadButton(label = upper.first, onPress = upper.second, modifier = Modifier.size(58.dp))
            }
            PadButton(
                label = systemLabel,
                icon = systemIcon,
                container = MaterialTheme.colorScheme.surfaceContainerHighest,
                content = MaterialTheme.colorScheme.onSurface,
                onPress = system,
                modifier = Modifier.size(48.dp),
            )
        }
    }
}

@Composable
private fun TouchpadPanel(viewModel: MainViewModel, remote: HeadsetRemote) {
    val density = LocalDensity.current.density
    val savedSpeed by viewModel.touchpadSpeed.collectAsState()
    var speed by remember(savedSpeed) { mutableFloatStateOf(savedSpeed) }
    val gain = TOUCHPAD_GAIN * speed / density

    Column(
        modifier = Modifier.fillMaxSize().padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Touchpad(
            hint = "Drag to move the pointer\nTap to click · Two-finger tap to right-click\nTwo fingers to scroll · Hold, then drag to drag",
            onMove = { dx, dy -> remote.move(dx * gain, dy * gain) },
            onScroll = { remote.scroll(it) },
            onButton = { primary, down -> remote.mouseButton(if (primary) MouseButton.Left else MouseButton.Right, down) },
            modifier = Modifier.fillMaxWidth().weight(1f).heightIn(min = 240.dp),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PadButton(
                label = "Click",
                round = false,
                onPress = { remote.mouseButton(MouseButton.Left, it) },
                modifier = Modifier.weight(1f).height(56.dp),
            )
            PadButton(
                label = "Right click",
                round = false,
                onPress = { remote.mouseButton(MouseButton.Right, it) },
                modifier = Modifier.weight(1f).height(56.dp),
            )
        }
        SpeedSlider("Pointer speed", speed, onChange = { speed = it }, onDone = { viewModel.setTouchpadSpeed(speed) })
    }
}

@Composable
private fun KeyboardPanel(viewModel: MainViewModel, remote: HeadsetRemote) {
    var text by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SupportingText("Select a text field in the headset, then type here. Letters, numbers and symbols from a US keyboard.")
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Text to type") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                val skipped = remote.type(text)
                if (skipped > 0) viewModel.snackbar = "Skipped $skipped character${if (skipped == 1) "" else "s"} the headset keyboard cannot type"
                text = ""
            },
            enabled = text.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Keyboard, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Type on headset")
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KeyChip("Esc", null) { remote.tap(KeyboardKey.Escape) }
            KeyChip("Tab", Icons.AutoMirrored.Rounded.KeyboardTab) { remote.tap(KeyboardKey.Tab) }
            KeyChip("Backspace", Icons.AutoMirrored.Rounded.KeyboardBackspace) { remote.tap(KeyboardKey.Backspace) }
            KeyChip("Enter", Icons.AutoMirrored.Rounded.KeyboardReturn) { remote.tap(KeyboardKey.Enter) }
            KeyChip("Space", null) { remote.tap(KeyboardKey.Space) }
            KeyChip("Delete", null) { remote.tap(KeyboardKey.Delete) }
            KeyChip("Home", null) { remote.tap(KeyboardKey.Home) }
            KeyChip("End", null) { remote.tap(KeyboardKey.End) }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KeyChip("Up", Icons.Rounded.KeyboardArrowUp) { remote.tap(KeyboardKey.Up) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeyChip("Left", Icons.Rounded.KeyboardArrowLeft) { remote.tap(KeyboardKey.Left) }
                KeyChip("Down", Icons.Rounded.KeyboardArrowDown) { remote.tap(KeyboardKey.Down) }
                KeyChip("Right", Icons.Rounded.KeyboardArrowRight) { remote.tap(KeyboardKey.Right) }
            }
        }
    }
}

@Composable
private fun KeyChip(label: String, icon: ImageVector?, onTap: () -> Unit) {
    PadButton(
        label = label,
        icon = icon,
        round = false,
        container = MaterialTheme.colorScheme.surfaceContainerHighest,
        content = MaterialTheme.colorScheme.onSurface,
        onPress = { down -> if (down) onTap() },
        modifier = Modifier.height(48.dp).width(if (icon != null) 64.dp else 88.dp),
    )
}

@Composable
private fun SpeedSlider(label: String, value: Float, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                "%.1f×".format(value),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(value = value, onValueChange = onChange, onValueChangeFinished = onDone, valueRange = SPEED_RANGE)
    }
}
