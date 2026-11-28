package com.nikakvo.phonedrive.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nikakvo.phonedrive.data.ChecksumType
import com.nikakvo.phonedrive.data.Content
import com.nikakvo.phonedrive.data.Expected
import com.nikakvo.phonedrive.data.Family
import com.nikakvo.phonedrive.data.Kind
import com.nikakvo.phonedrive.data.ImageFile
import com.nikakvo.phonedrive.data.Paths
import com.nikakvo.phonedrive.ui.MainViewModel
import com.nikakvo.phonedrive.ui.Screen
import com.nikakvo.phonedrive.ui.formatDate
import com.nikakvo.phonedrive.ui.formatSize
import com.nikakvo.phonedrive.data.Detect
import com.nikakvo.phonedrive.ui.theme.AppBarBlue
import com.nikakvo.phonedrive.ui.theme.Divider
import com.nikakvo.phonedrive.ui.theme.Bad
import com.nikakvo.phonedrive.ui.theme.Ok
import com.nikakvo.phonedrive.ui.theme.familyColor
import com.nikakvo.phonedrive.ui.theme.TextSecondary
import com.nikakvo.phonedrive.ui.theme.modeColor
import com.nikakvo.phonedrive.ui.theme.Warn
import com.nikakvo.phonedrive.usb.CD_CAP_BYTES
import com.nikakvo.phonedrive.usb.CD_MIN_BYTES
import com.nikakvo.phonedrive.usb.HostMode
import com.nikakvo.phonedrive.ui.linkReason
import com.nikakvo.phonedrive.usb.Link
import com.nikakvo.phonedrive.usb.UsbState

private sealed interface Dlg {
    data class Host(val img: ImageFile) : Dlg
    data class ConfirmWritable(val img: ImageFile) : Dlg
    data class Eject(val img: ImageFile) : Dlg
    data class Menu(val img: ImageFile) : Dlg
    data class Rename(val img: ImageFile) : Dlg
    data class Resize(val img: ImageFile) : Dlg
    data class Delete(val img: ImageFile) : Dlg
    data class ChecksumPick(val img: ImageFile) : Dlg
    data class ChecksumResult(val img: ImageFile, val type: ChecksumType, val hash: String) : Dlg
    data class Info(val title: String, val text: String) : Dlg
    data class VerifyResult(val img: ImageFile, val expected: Expected, val actual: String) : Dlg
}

fun modeIcon(mode: HostMode): ImageVector = when (mode) {
    HostMode.READ_ONLY -> Icons.Filled.Lock
    HostMode.WRITABLE -> Icons.Outlined.Edit
    HostMode.CDROM -> Icons.Filled.Album
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MainScreen(vm: MainViewModel, go: (Screen) -> Unit) {
    val usb by vm.usb.collectAsStateWithLifecycle()
    val images by vm.images.collectAsStateWithLifecycle()
    val listError by vm.listError.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val created by vm.created.collectAsStateWithLifecycle()
    val hasCdrom by vm.hasCdrom.collectAsStateWithLifecycle()
    val contents by vm.contents.collectAsStateWithLifecycle()
    val cdCapped by vm.cdCapped.collectAsStateWithLifecycle()
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    var picking by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            PdTopBar("PhoneDrive", actions = {
                IconButton(onClick = vm::refresh) { Icon(Icons.Filled.Refresh, "Refresh") }
                IconButton(onClick = { go(Screen.SETTINGS) }) { Icon(Icons.Filled.Settings, "Settings") }
                IconButton(onClick = { go(Screen.HELP) }) { Icon(Icons.AutoMirrored.Filled.HelpOutline, "Help") }
            })
        },
        floatingActionButton = {
            // Creating needs a folder: no + until one is chosen.
            if (settings.imageDir.isNotEmpty()) {
                FloatingActionButton(onClick = { go(Screen.CREATE) }, containerColor = AppBarBlue, contentColor = Color.White) {
                    Icon(Icons.Filled.Add, "Create blank image")
                }
            }
        },
        snackbarHost = { SnackbarHost(LocalSnackbar.current) },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            StatusRow(usb) { go(Screen.STATUS) }
            HorizontalDivider(color = Divider)
            val err = listError
            when {
                !settings.loaded -> {}
                settings.imageDir.isEmpty() -> EmptyState(
                    "Choose a folder for your images",
                    "PhoneDrive lists the .iso and .img files of one folder in the phone's internal storage. Choose " +
                        "a folder you already have (DriveDroid used \"iso\") or create a new one.",
                    action = "CHOOSE FOLDER",
                ) { picking = true }
                err != null -> EmptyState("Images folder not found", err, action = "CHOOSE FOLDER") { picking = true }
                images.isEmpty() -> EmptyState(
                    "No images yet",
                    "Put .iso or .img files into ${settings.imageDir}, or tap + to create a blank image.",
                )
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(images, key = { it.rootPath }) { img ->
                        val hostedMode = usb?.takeIf { it.file == img.rootPath }?.mode
                        val content = contents[img.rootPath]
                        ImageRow(
                            img = img,
                            content = content,
                            summary = content?.let { rowSummary(img, it, cdCapped) },
                            hostedMode = hostedMode,
                            onClick = {
                                dlg = when {
                                    hostedMode != null -> Dlg.Eject(img)
                                    content != null && !content.hostable -> Dlg.Info(img.name, notHostableText(content))
                                    else -> Dlg.Host(img)
                                }
                            },
                            onLongClick = { dlg = Dlg.Menu(img) },
                        )
                        HorizontalDivider(color = Divider)
                    }
                }
            }
        }
    }

    if (picking) FolderPicker(
        vm = vm,
        start = settings.imageDir,
        onDismiss = { picking = false },
        onPick = { vm.setImageDir(it); picking = false },
    )

    val hostedFile = usb?.file.orEmpty()
    when (val d = dlg) {
        null -> {}
        is Dlg.Host -> HostSheet(
            img = d.img,
            content = contents[d.img.rootPath],
            cdCapped = cdCapped,
            cdromAvailable = hasCdrom,
            onDismiss = { dlg = null },
            onPick = { mode ->
                // Writing changes the file. Warn unless PhoneDrive created this image for exactly that.
                dlg = if (mode == HostMode.WRITABLE && d.img.rootPath !in created) Dlg.ConfirmWritable(d.img)
                else { vm.host(d.img, mode); null }
            },
        )
        is Dlg.ConfirmWritable -> AlertDialog(
            onDismissRequest = { dlg = null },
            icon = { Icon(Icons.Filled.Warning, null, tint = Warn) },
            title = { Text("Host writable?") },
            text = {
                val iso = contents[d.img.rootPath]?.cdromUseful ?: d.img.isIso
                Text(
                    "In writable mode the PC can change ${d.img.name}. Windows alone already writes to every " +
                        "writable drive (for example a \"System Volume Information\" folder)" +
                        (if (iso) ", so an ISO will no longer match its original checksum." else ", so the image will not stay exactly as it is now.") +
                        "\n\nUse Read-only USB" + (if (iso) " or CD-ROM" else "") + " to keep the image unchanged."
                )
            },
            confirmButton = { TextButton(onClick = { vm.host(d.img, HostMode.WRITABLE); dlg = null }) { Text("HOST WRITABLE") } },
            dismissButton = { TextButton(onClick = { vm.host(d.img, HostMode.READ_ONLY); dlg = null }) { Text("READ-ONLY") } },
        )
        is Dlg.Eject -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text("Eject ${d.img.name}?") },
            text = { Text("Eject the drive on the PC first if files are still being copied to it.") },
            confirmButton = { TextButton(onClick = { vm.eject(); dlg = null }) { Text("EJECT") } },
            dismissButton = { TextButton(onClick = { dlg = null }) { Text("CANCEL") } },
        )
        is Dlg.Menu -> {
            val hosted = d.img.rootPath == hostedFile
            AlertDialog(
                onDismissRequest = { dlg = null },
                title = { Text(d.img.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column {
                        if (hosted) Text(
                            "This image is hosted. Eject it to rename, resize or delete it.",
                            color = Warn, modifier = Modifier.padding(bottom = 8.dp),
                        )
                        MenuItem("Verify against checksum list") {
                            dlg = null
                            vm.verify(d.img) { exp, actual -> dlg = Dlg.VerifyResult(d.img, exp, actual) }
                        }
                        MenuItem("Calculate checksum") { dlg = Dlg.ChecksumPick(d.img) }
                        MenuItem("Rename", enabled = !hosted) { dlg = Dlg.Rename(d.img) }
                        MenuItem("Resize (grow)", enabled = !hosted) { dlg = Dlg.Resize(d.img) }
                        MenuItem("Delete", enabled = !hosted) { dlg = Dlg.Delete(d.img) }
                    }
                },
                confirmButton = { TextButton(onClick = { dlg = null }) { Text("CLOSE") } },
            )
        }
        is Dlg.Rename -> {
            var name by remember(d) { mutableStateOf(d.img.name) }
            val valid = name.isNotBlank() && !name.contains('/') && name != d.img.name && !name.startsWith(".")
            AlertDialog(
                onDismissRequest = { dlg = null },
                title = { Text("Rename image") },
                text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("File name") }) },
                confirmButton = {
                    TextButton(enabled = valid, onClick = { vm.rename(d.img, name.trim()); dlg = null }) { Text("RENAME") }
                },
                dismissButton = { TextButton(onClick = { dlg = null }) { Text("CANCEL") } },
            )
        }
        is Dlg.Resize -> {
            var text by remember(d) { mutableStateOf("") }
            var unit by remember(d) { mutableStateOf(SizeUnit.GB) }
            val bytes = parseSize(text, unit)
            val valid = bytes != null && bytes > d.img.size
            AlertDialog(
                onDismissRequest = { dlg = null },
                title = { Text("Resize ${d.img.name}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column {
                        Text("Current size: ${formatSize(d.img.size)}")
                        Spacer(Modifier.height(12.dp))
                        SizeField("New size", text, { text = it }, unit, { unit = it })
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Only growing is possible. Partitions inside the image keep their size. Windows can " +
                                "extend only NTFS partitions; FAT32 and exFAT need a tool such as GParted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = { TextButton(enabled = valid, onClick = { vm.grow(d.img, bytes!!); dlg = null }) { Text("RESIZE") } },
                dismissButton = { TextButton(onClick = { dlg = null }) { Text("CANCEL") } },
            )
        }
        is Dlg.Delete -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text("Delete ${d.img.name}?") },
            text = { Text("The file (${formatSize(d.img.size)}) is deleted from the phone. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { vm.delete(d.img); dlg = null }) { Text("DELETE", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { dlg = null }) { Text("CANCEL") } },
        )
        is Dlg.ChecksumPick -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text("Choose a checksum type") },
            text = {
                Column {
                    ChecksumType.entries.forEach { t ->
                        MenuItem(t.label) {
                            dlg = null
                            vm.checksum(d.img, t) { hash -> dlg = Dlg.ChecksumResult(d.img, t, hash) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dlg = null }) { Text("CANCEL") } },
        )
        is Dlg.ChecksumResult -> {
            val copyText = rememberCopyText()
            AlertDialog(
                onDismissRequest = { dlg = null },
                title = { Text("${d.type.label} of ${d.img.name}") },
                text = { SelectionContainer { Text(d.hash, fontFamily = FontFamily.Monospace) } },
                confirmButton = { TextButton(onClick = { dlg = null }) { Text("CLOSE") } },
                dismissButton = { TextButton(onClick = { copyText(d.hash) }) { Text("COPY") } },
            )
        }
        is Dlg.VerifyResult -> {
            val notListed = d.expected.hash.isEmpty()
            val match = !notListed && d.expected.hash.equals(d.actual, ignoreCase = true)
            AlertDialog(
                onDismissRequest = { dlg = null },
                icon = {
                    Icon(if (match) Icons.Filled.CheckCircle else Icons.Filled.Error, null, tint = if (match) Ok else Bad)
                },
                title = {
                    Text(
                        when { match -> "Checksum matches"; notListed -> "Not in any checksum list"; else -> "Checksum MISMATCH" },
                        color = if (match) Ok else Bad,
                    )
                },
                text = {
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                when {
                                    match && d.expected.listedName != null ->
                                        "${d.img.name} is exactly ${d.expected.listedName} from ${d.expected.source} " +
                                            "(the image was renamed after download)."
                                    match -> "${d.img.name} is exactly the file described in ${d.expected.source}."
                                    notListed -> "No line in ${d.expected.source} has the name ${d.img.name}, and its " +
                                        "${d.expected.type.label} is not in any of these lists either. The image was changed " +
                                        "or damaged, or the lists are for other files or versions."
                                    else -> "${d.img.name} differs from the file described in ${d.expected.source}. " +
                                        "It was changed or damaged, or the list is for another version."
                                }
                            )
                            if (!notListed) {
                                Text("Expected (${d.expected.type.label})", style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(d.expected.hash, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Actual" + if (notListed) " (${d.expected.type.label})" else "", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(d.actual, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                                color = if (match) Ok else Bad)
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { dlg = null }) { Text("CLOSE") } },
            )
        }
        is Dlg.Info -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text(d.title) },
            text = { Text(d.text) },
            confirmButton = { TextButton(onClick = { dlg = null }) { Text("OK") } },
        )
    }
}

@Composable
private fun MenuItem(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        text,
        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(vertical = 12.dp),
    )
}

@Composable
fun StatusRow(usb: UsbState?, onClick: () -> Unit) {
    // Banner colour only from real state: green = the PC really has the drive, amber = loaded but not
    // (yet) visible to the PC, grey = nothing hosted.
    val mode = usb?.mode
    val (text, color) = when {
        usb == null -> "Reading USB state..." to MaterialTheme.colorScheme.onSurfaceVariant
        !usb.loaded -> "Not hosting any images" to MaterialTheme.colorScheme.onSurfaceVariant
        !usb.linked -> "Loaded ${Paths.name(usb.file)} - not visible to the PC" to Warn
        usb.exposed && usb.link == Link.CONNECTED -> "Hosting ${Paths.name(usb.file)} (${mode?.short})" to Ok
        // Reason first, so it stays readable when a long image name is cut.
        else -> "${linkReason(usb.link).replaceFirstChar { it.uppercase() }} - ${Paths.name(usb.file)}" to Warn
    }
    val bg = when (color) {
        Ok -> Ok.copy(alpha = 0.16f)
        Warn -> Warn.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).background(bg)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Usb, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.ArrowForward, "Status", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Icon and colour for a detected content kind (null = not detected yet). The shape tells disc from disk, the
 * colour of ISOs and disks tells Windows / Linux / data (grey = not known).
 */
private fun kindIcon(img: ImageFile, c: Content?): Pair<ImageVector, Color> = when (c?.kind) {
    Kind.HYBRID_ISO, Kind.ISO -> Icons.Outlined.Album to (familyColor(c.family) ?: TextSecondary)
    Kind.GPT_DISK, Kind.MBR_DISK, Kind.VOLUME, Kind.VHD_FIXED -> Icons.Filled.SdStorage to (familyColor(c.family) ?: TextSecondary)
    Kind.VENTOY -> Icons.Filled.Apps to Warn
    Kind.BLANK -> Icons.Outlined.SdStorage to TextSecondary
    Kind.DMG -> Icons.Filled.Laptop to TextSecondary
    Kind.COMPRESSED -> Icons.Filled.FolderZip to Warn
    Kind.UNSUPPORTED -> Icons.Filled.Block to TextSecondary
    Kind.CHECKSUMS -> Icons.Outlined.Description to TextSecondary
    Kind.UNKNOWN -> Icons.AutoMirrored.Outlined.HelpOutline to TextSecondary
    null -> (if (img.isIso) Icons.Outlined.Album else Icons.Filled.SdStorage) to TextSecondary
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ImageRow(
    img: ImageFile,
    content: Content?,
    summary: String?,
    hostedMode: HostMode?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val mc = hostedMode?.let { modeColor(it) }
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min)
            .background(mc?.copy(alpha = 0.10f) ?: Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Coloured bar on the left of the hosted image.
        Box(Modifier.width(4.dp).fillMaxHeight().background(mc ?: Color.Transparent))
        Row(Modifier.weight(1f).padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val (icon, tint) = kindIcon(img, content)
            Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(img.name, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (hostedMode != null) FontWeight.SemiBold else FontWeight.Normal)
                val line = (summary ?: "Checking...") + " - " + formatDate(img.modified)
                val bad = line.indexOf(Detect.TOO_BIG.trim())
                val family = content?.family ?: Family.NONE
                Text(
                    buildAnnotatedString {
                        // The family word in its colour (the word is always there, so colour is never the only sign)
                        if (family != Family.NONE) {
                            withStyle(SpanStyle(color = familyColor(family) ?: TextSecondary, fontWeight = FontWeight.SemiBold)) {
                                append(family.label)
                            }
                            append(" - ")
                        }
                        // "(damaged: ...)" in red so it stands out in a long list
                        if (bad < 0) append(line) else {
                            append(line.substring(0, bad))
                            withStyle(SpanStyle(color = Bad)) { append(Detect.TOO_BIG.trim()) }
                            append(line.substring(bad + Detect.TOO_BIG.trim().length))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(formatSize(img.size), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (hostedMode != null && mc != null) ModeChip(hostedMode, mc)
            }
        }
    }
}

@Composable
private fun ModeChip(mode: HostMode, color: Color) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.22f)).padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(modeIcon(mode), null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(mode.short, color = color, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun EmptyState(title: String, text: String, action: String? = null, onAction: () -> Unit = {}) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (action != null) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(containerColor = AppBarBlue, contentColor = Color.White),
                ) { Text(action) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HostSheet(
    img: ImageFile,
    content: Content?,
    cdCapped: Boolean?,
    cdromAvailable: Boolean,
    onDismiss: () -> Unit,
    onPick: (HostMode) -> Unit,
) {
    val cdNote = cdromNote(img, content, cdCapped)
    // Compact: one line per mode (like DriveDroid's host menu), image name and detected content on top.
    ModalBottomSheet(onDismissRequest = onDismiss, dragHandle = null) {
        Column(Modifier.padding(top = 16.dp, bottom = 8.dp)) {
            Text("Host image using...", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp))
            // Same text as the row, so header, row and CD-ROM line never disagree.
            Text(img.name + (content?.let { " - ${rowSummary(img, it, cdCapped)}" } ?: ""), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp).padding(top = 2.dp, bottom = 6.dp))
            // A plain ISO (no partition table) only works as CD-ROM, so CD-ROM goes first for it.
            val order = if (content?.kind == Kind.ISO && cdNote == null) listOf(HostMode.CDROM, HostMode.READ_ONLY, HostMode.WRITABLE)
            else listOf(HostMode.READ_ONLY, HostMode.WRITABLE, HostMode.CDROM)
            order.forEach { m ->
                when {
                    m == HostMode.CDROM && !cdromAvailable -> {}
                    m == HostMode.CDROM && cdNote != null -> SheetOption(m, cdNote) { onPick(it) }
                    else -> SheetOption(m, null) { onPick(it) }
                }
            }
        }
    }
}

@Composable
private fun SheetOption(mode: HostMode, note: String?, onPick: (HostMode) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onPick(mode) }.padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(modeIcon(mode), null, tint = if (note == null) modeColor(mode) else TextSecondary)
        Spacer(Modifier.width(20.dp))
        Column {
            Text("${mode.label} on Mass Storage 1",
                color = if (note == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

private fun notHostableText(c: Content): String = when (c.kind) {
    Kind.COMPRESSED -> "${c.summary}.\n\nThe PC cannot read a compressed file as a drive. Unpack it to an .img or .iso " +
        "first (for example with a file manager on the phone, or on the PC), then host that file."
    Kind.CHECKSUMS -> "This is a checksum list, not an image. Long-press an image and choose \"Verify against " +
        "checksum list\" to compare the image with it."
    else -> "${c.summary}.\n\nThis kind of file is not a disk image the PC can use over USB."
}

/** Why CD-ROM will not work for this image, or null when it will. */
private fun cdromNote(img: ImageFile, c: Content?, cdCapped: Boolean?): String? = when {
    c != null && !c.cdromUseful -> "drive will be empty - not an ISO"
    img.size < CD_MIN_BYTES -> "too small for CD-ROM (under 600 KB)"
    img.size > CD_CAP_BYTES && cdCapped == true -> "this kernel shows only the first 2.3 GB - use Read-only USB"
    img.size > CD_CAP_BYTES && cdCapped == null -> "may show only the first 2.3 GB on this kernel"
    else -> null
}

/** Row subtitle: the detected content, adjusted when CD-ROM cannot work on this kernel. */
private fun rowSummary(img: ImageFile, c: Content, cdCapped: Boolean?): String {
    val big = img.size > CD_CAP_BYTES && cdCapped == true
    return when {
        c.kind == Kind.HYBRID_ISO && big -> "Hybrid ISO - use Read-only USB"
        c.kind == Kind.ISO && big -> "ISO image - too big for CD-ROM on this kernel"
        c.kind == Kind.ISO && img.size < CD_MIN_BYTES -> "ISO image - too small for CD-ROM"
        else -> c.summary
    }
}
