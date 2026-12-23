package com.nikakvo.phonedrive.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nikakvo.phonedrive.ui.MainViewModel
import com.nikakvo.phonedrive.ui.Screen
import com.nikakvo.phonedrive.ui.theme.Accent
import com.nikakvo.phonedrive.ui.theme.Bad
import com.nikakvo.phonedrive.ui.theme.Ok
import com.nikakvo.phonedrive.ui.theme.OnAccent
import com.nikakvo.phonedrive.ui.theme.Warn
import com.nikakvo.phonedrive.usb.BootTarget
import com.nikakvo.phonedrive.usb.Brand
import com.nikakvo.phonedrive.usb.Key
import com.nikakvo.phonedrive.usb.KeyPhase
import com.nikakvo.phonedrive.usb.KeySession
import com.nikakvo.phonedrive.usb.UsbState

/** Boot key: the phone is a USB keyboard and presses the boot menu or BIOS key when the PC starts. */
@Composable
fun BootKeyScreen(vm: MainViewModel, go: (Screen) -> Unit, onBack: () -> Unit) {
    val usb by vm.usb.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val session by vm.keySession.collectAsStateWithLifecycle()
    val available by vm.hasKeyboard.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf(false) }
    val brand = Brand.of(settings.bootBrand)
    val hosting = usb?.loaded == true && usb?.linked == true
    val connected = usb?.keyboard == true

    Scaffold(
        topBar = {
            PdTopBar("Boot key", onBack = onBack, actions = {
                IconButton(onClick = { go(Screen.HELP) }) { Icon(Icons.AutoMirrored.Filled.HelpOutline, "Help") }
            })
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                StateCard(usb, session, available, hosting, connected)

                if (session.active) {
                    Button(
                        onClick = vm::stopBootKey,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Bad, contentColor = Color.White),
                    ) { Text("STOP") }
                    if (session.phase == KeyPhase.WAIT_RESTART || session.phase == KeyPhase.WAIT_START) {
                        OutlinedButton(onClick = vm::bootKeyNow, modifier = Modifier.fillMaxWidth()) {
                            Text("PRESS ${session.plan?.label.orEmpty().uppercase()} NOW, DO NOT WAIT")
                        }
                    }
                } else {
                    Panel {
                        Column(Modifier.fillMaxWidth().clickable { choosing = true }.padding(vertical = 4.dp)) {
                            Text("Computer", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(brand?.label ?: "Tap to choose the brand", style = MaterialTheme.typography.titleMedium,
                                color = if (brand == null) Accent else MaterialTheme.colorScheme.onSurface)
                        }
                        val ready = available && hosting && brand != null
                        BootTarget.entries.forEach { t ->
                            Button(
                                onClick = { brand?.let { vm.bootKey(it, t) } },
                                enabled = ready,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                            ) { Text(t.label.uppercase() + (brand?.let { " (${it.plan(t).label})" } ?: "")) }
                        }
                        brand?.note?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Panel {
                    Text("Nothing opened?", style = MaterialTheme.typography.titleMedium)
                    Text("Many PCs ignore every USB keyboard at start while Fast Boot is on in the BIOS. Open the BIOS once " +
                        "with the PC's own keyboard, turn Fast Boot off and the boot menu on, then try again. If Windows " +
                        "still starts, hold Shift and click Restart, then Troubleshoot, Advanced options, UEFI Firmware Settings.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Panel {
                    Text("Key pad", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (connected) "Every tap goes to the PC at once, also to a running Windows. It stops the automatic " +
                            "key presses. Use it to move in the boot menu or for a key that is not in the list."
                        else "For moving in the boot menu, or for a key that is not in the list. Connect the keyboard first: " +
                            "the drive re-connects for about a second.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!connected) OutlinedButton(
                        onClick = vm::connectKeyboard, enabled = available && hosting && !session.active,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("CONNECT KEYBOARD") }
                    KeyPad(enabled = connected && session.phase != KeyPhase.ADDING, onKey = vm::pressKey)
                }

                if (connected && !session.active) Panel {
                    Text("The keyboard stays connected until you eject the image. Removing it now re-connects the drive for " +
                        "about a second: do not do it while the PC starts or installs from the phone.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = vm::removeKeyboard, modifier = Modifier.fillMaxWidth()) { Text("REMOVE KEYBOARD") }
                }
            }
            SnackbarHost(LocalSnackbar.current)
        }
    }

    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text("Computer") },
        text = {
            LazyColumn(Modifier.heightIn(max = 440.dp)) {
                items(Brand.entries) { b ->
                    val pick = { vm.setBootBrand(b); choosing = false }
                    Row(Modifier.fillMaxWidth().clickable(onClick = pick).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = b == brand, onClick = pick)
                        Column {
                            Text(b.label)
                            Text("Boot menu: ${b.bootMenu.label}. BIOS: ${b.bios.label}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text("CLOSE") } },
    )
}

@Composable
private fun StateCard(usb: UsbState?, s: KeySession, available: Boolean, hosting: Boolean, connected: Boolean) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val (title, text, color) = when {
        !available -> Triple("Not available", "This kernel has no USB keyboard support (CONFIG_USB_CONFIGFS_F_HID).", Bad)
        usb == null -> Triple("Reading USB state...", "", grey)
        !hosting -> Triple("Host an image first", "The PC should have something to start from: host an ISO or a bootable " +
            "image on the main screen, then come back here.", Warn)
        else -> when (s.phase) {
            KeyPhase.ADDING -> Triple("Connecting the keyboard...", "The drive re-connects for about a second.", Warn)
            KeyPhase.WAIT_RESTART -> Triple("Restart the PC now", "The PC is running. PhoneDrive presses ${s.plan?.label} " +
                "as soon as it starts again.", Warn)
            KeyPhase.WAIT_START -> Triple("Waiting for the PC to start", "If the PC is off, turn it on now. " +
                "Keep the cable connected.", Warn)
            KeyPhase.SENDING -> Triple("Pressing ${s.plan?.steps?.getOrNull(s.step)?.key?.label.orEmpty()}",
                "Look at the PC. When the ${if (s.target == BootTarget.BIOS) "BIOS" else "boot menu"} is open, tap STOP or use " +
                    "the key pad or the PC's keyboard.", Ok)
            KeyPhase.DONE -> Triple("Keys sent", "PhoneDrive cannot see the PC's screen. In the boot menu choose the drive " +
                "that starts with \"PhoneDrv\".", Ok)
            KeyPhase.TIMEOUT -> Triple("The PC did not start", "PhoneDrive stopped waiting after 30 minutes.", Warn)
            KeyPhase.IDLE -> if (connected) Triple("Keyboard connected", "The PC sees the phone as a USB drive and a keyboard.", Ok)
            else Triple("Ready", "The phone becomes a USB keyboard and presses the start key for you. Works with a PC that is " +
                "running and with one that is off.", grey)
        }
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        if (text.isNotEmpty()) Text(text, color = grey)
    }
}

/** A card like the ones on the main screen. */
@Composable
private fun Panel(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

private val padRows: List<List<Key>> = listOf(
    listOf(Key.ESC, Key.TAB, Key.DEL),
    listOf(Key.F1, Key.F2, Key.F3, Key.F4),
    listOf(Key.F5, Key.F6, Key.F7, Key.F8),
    listOf(Key.F9, Key.F10, Key.F11, Key.F12),
    listOf(Key.PAGE_UP, Key.UP, Key.PLUS),
    listOf(Key.LEFT, Key.ENTER, Key.RIGHT),
    listOf(Key.PAGE_DOWN, Key.DOWN, Key.MINUS),
    listOf(Key.SPACE, Key.CTRL_ALT_DEL),
)

@Composable
private fun KeyPad(enabled: Boolean, onKey: (Key) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        padRows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { k ->
                    OutlinedButton(
                        onClick = { onKey(k) }, enabled = enabled,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) { Text(k.label, maxLines = 1) }
                }
            }
        }
    }
}
