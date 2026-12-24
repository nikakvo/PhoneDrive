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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nikakvo.phonedrive.ui.MainViewModel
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

/**
 * Boot menu / BIOS setup on the main screen, in the place of the image list: the phone is a USB keyboard and presses
 * the key for [target] when the PC starts. [onImages] goes back to the list, [onHelp] opens Help.
 */
@Composable
fun BootKeyPage(vm: MainViewModel, target: BootTarget, onImages: () -> Unit, onHelp: () -> Unit) {
    val usb by vm.usb.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val session by vm.keySession.collectAsStateWithLifecycle()
    val available by vm.hasKeyboard.collectAsStateWithLifecycle()
    val choosing by vm.pickBrand.collectAsStateWithLifecycle()
    val brand = Brand.of(settings.bootBrand)
    val hosting = usb?.loaded == true && usb?.linked == true
    val connected = usb?.keyboard == true

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StateCard(usb, session, available, hosting, connected)
        if (connected) {
            // Above the key pad everything keeps its height, whatever the state: the first tap on the pad turns the
            // boot key off, and the keys must not move under the finger.
            ActionRow(vm, session, brand, target, ready = available && hosting)
            Panel {
                KeyPad(enabled = session.phase != KeyPhase.ADDING, onKey = vm::pressKey)
                Text("Every tap goes to the PC at once, also to a running Windows. It stops the automatic key presses.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            if (available && usb != null && !hosting) OutlinedButton(onClick = onImages, modifier = Modifier.fillMaxWidth()) {
                Text("SHOW IMAGES")
            }
            Panel {
                Column(Modifier.fillMaxWidth().clickable { vm.setPickBrand(true) }.padding(vertical = 4.dp)) {
                    Text("Computer", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(brand?.label ?: "Tap to choose the brand", style = MaterialTheme.typography.titleMedium,
                        color = if (brand == null) Accent else MaterialTheme.colorScheme.onSurface)
                }
                Button(
                    onClick = { brand?.let { vm.bootKey(it, target) } },
                    enabled = available && hosting && brand != null && !session.active,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                ) {
                    Text("TURN ON ${target.label.uppercase()}" + (brand?.let { " (${it.plan(target).label})" } ?: ""))
                }
            }
        }

        brand?.note?.let {
            Panel { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Panel {
            Text("Nothing opened?", style = MaterialTheme.typography.titleMedium)
            Text("Many PCs ignore every USB keyboard at start while Fast Boot is on in the BIOS. Open the BIOS once " +
                "with the PC's own keyboard, turn Fast Boot off and the boot menu on, then try again. If Windows " +
                "still starts, hold Shift and click Restart, then Troubleshoot, Advanced options, UEFI Firmware Settings.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onHelp) { Text("HELP") }
        }
        if (target == BootTarget.BOOT_MENU) Panel {
            Text("The menu opened, but the image does not start?", style = MaterialTheme.typography.titleMedium)
            Text("Secure Boot in the BIOS blocks some systems, for example Kali Linux. Turn it off with BIOS setup, start the " +
                "image, and turn it on again afterwards. If Windows uses BitLocker or device encryption, have its recovery " +
                "key at hand first: Windows may ask for it.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (!connected) Panel {
            Text("Key pad", style = MaterialTheme.typography.titleMedium)
            Text("For moving in the boot menu, or for a key that is not in the list. It appears with the keyboard: turn the " +
                "boot key on, or connect only the keyboard. The drive re-connects for about a second.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(
                onClick = vm::connectKeyboard, enabled = available && hosting && !session.active,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("CONNECT KEYBOARD") }
        }
        if (connected && !session.active) Panel {
            Text("The keyboard stays connected until you eject the image. Removing it now re-connects the drive for " +
                "about a second: do not do it while the PC starts or installs from the phone.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = vm::removeKeyboard, modifier = Modifier.fillMaxWidth()) { Text("REMOVE KEYBOARD") }
        }
    }

    if (choosing) AlertDialog(
        onDismissRequest = { vm.setPickBrand(false) },
        title = { Text("Computer") },
        text = {
            LazyColumn(Modifier.heightIn(max = 440.dp)) {
                items(Brand.entries) { b ->
                    val pick = { vm.setBootBrand(b); vm.setPickBrand(false) }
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
        confirmButton = { TextButton(onClick = { vm.setPickBrand(false) }) { Text("CLOSE") } },
    )
}

/** One row of two buttons, always the same height: PRESS NOW and TURN OFF while on, the computer and TURN ON while off. */
@Composable
private fun ActionRow(vm: MainViewModel, s: KeySession, brand: Brand?, target: BootTarget, ready: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Room for two lines of a long brand name, also with a large font.
        val line = with(LocalDensity.current) { MaterialTheme.typography.labelLarge.lineHeight.toDp() }
        val size = Modifier.weight(1f).height(maxOf(52.dp, line * 2 + 12.dp))
        val inside = PaddingValues(horizontal = 8.dp)
        if (s.active) {
            OutlinedButton(
                onClick = vm::bootKeyNow, enabled = s.phase == KeyPhase.WAIT_RESTART || s.phase == KeyPhase.WAIT_START,
                modifier = size, contentPadding = inside,
            ) { Text("PRESS NOW", maxLines = 1) }
            Button(
                onClick = vm::stopBootKey, modifier = size, contentPadding = inside,
                colors = ButtonDefaults.buttonColors(containerColor = Bad, contentColor = Color.White),
            ) { Text("TURN OFF", maxLines = 1) }
        } else {
            OutlinedButton(onClick = { vm.setPickBrand(true) }, modifier = size, contentPadding = inside) {
                // The whole name in two lines; where even that is too narrow, the name without the other models.
                var short by remember(brand, LocalConfiguration.current) { mutableStateOf(false) }
                Text(
                    (if (short) brand?.short else brand?.label) ?: "Computer",
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (it.hasVisualOverflow) short = true },
                )
            }
            Button(
                onClick = { brand?.let { vm.bootKey(it, target) } }, enabled = ready && brand != null,
                modifier = size, contentPadding = inside,
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
            ) { Text("TURN ON", maxLines = 1) }
        }
    }
}

@Composable
private fun StateCard(usb: UsbState?, s: KeySession, available: Boolean, hosting: Boolean, connected: Boolean) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    // The texts of the states with a keyboard fit into three lines: the card must not change its height then.
    val (title, text, color) = when {
        !available -> Triple("Not available", "This kernel has no USB keyboard support (CONFIG_USB_CONFIGFS_F_HID).", Bad)
        usb == null -> Triple("Reading USB state...", "", grey)
        !hosting -> Triple("Host an image first", "The PC should have something to start from: host an ISO or a bootable " +
            "image from the list, then come back here.", Warn)
        else -> when (s.phase) {
            KeyPhase.ADDING -> Triple("Connecting the keyboard...", "The drive re-connects for about a second.", Warn)
            KeyPhase.WAIT_RESTART -> Triple("Restart the PC now", "PhoneDrive ${s.plan?.will} when it starts again. " +
                "Is it starting right now? Tap PRESS NOW.", Warn)
            KeyPhase.WAIT_START -> Triple("Waiting for the PC to start", "Turn the PC on and keep the cable connected. " +
                "PhoneDrive ${s.plan?.will}.", Warn)
            KeyPhase.SENDING -> Triple(s.plan?.doing(s.step).orEmpty(), "Look at the PC. " +
                (if (s.target == BootTarget.BIOS) "BIOS" else "Boot menu") + " open? Go on with the keys below or its own keyboard.", Ok)
            KeyPhase.DONE -> Triple("Keys sent", (if (s.target == BootTarget.BIOS) "In the BIOS go on with the keys below or " +
                "the PC's own keyboard. " else "In the boot menu choose the drive that starts with \"PhoneDrv\". ") +
                "PhoneDrive cannot see the PC's screen.", Ok)
            KeyPhase.TIMEOUT -> Triple("The PC did not start", "PhoneDrive stopped waiting after 30 minutes.", Warn)
            KeyPhase.IDLE -> if (connected) Triple("Keyboard connected", "The PC sees the phone as a USB drive and a keyboard.", Ok)
            else Triple("Ready", "The phone becomes a USB keyboard and presses the start key for you. Works with a PC that is " +
                "running and with one that is off. Choose the computer, then tap the button again to turn it on.", grey)
        }
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (connected) Text(text, color = grey, minLines = 3, maxLines = 3, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium)
        else if (text.isNotEmpty()) Text(text, color = grey)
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

/** The keys for a menu come first, so they are on the screen without scrolling. */
private val padRows: List<List<Key>> = listOf(
    listOf(Key.ESC, Key.UP, Key.DEL),
    listOf(Key.LEFT, Key.ENTER, Key.RIGHT),
    listOf(Key.TAB, Key.DOWN, Key.SPACE),
    listOf(Key.F1, Key.F2, Key.F3, Key.F4),
    listOf(Key.F5, Key.F6, Key.F7, Key.F8),
    listOf(Key.F9, Key.F10, Key.F11, Key.F12),
    listOf(Key.PAGE_UP, Key.PAGE_DOWN, Key.PLUS, Key.MINUS),
    listOf(Key.CTRL_ALT_DEL),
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
