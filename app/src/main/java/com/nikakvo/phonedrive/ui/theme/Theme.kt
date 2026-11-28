package com.nikakvo.phonedrive.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Classic look: blue app bar, dark list, coral action button, light-blue accents.
val AppBarBlue = Color(0xFF0277BD)
val Coral = Color(0xFFFF6E6E)
val AccentBlue = Color(0xFF4FC3F7)
val Background = Color(0xFF1C1C1E)
val Surface = Color(0xFF262628)
val Divider = Color(0xFF333336)
val TextSecondary = Color(0xFFA0A0A6)
val Ok = Color(0xFF66BB6A)
val Warn = Color(0xFFFFB74D)
val Bad = Color(0xFFEF5350)
val CdPurple = Color(0xFFB39DDB)
val DiskTeal = Color(0xFF4DB6AC)

// What an image is for (type icon + word in the list). Not green, orange or purple: those are the hosting modes.
val WindowsBlue = Color(0xFF42A5F5)
val LinuxYellow = Color(0xFFFDD835)
val DataTeal = DiskTeal

// Create screen: each choice has its own accent while selected, neutral otherwise.
val ChoiceNone = Color(0xFFB0BEC5)
val ChoiceExfat = Color(0xFF4DD0E1)
val ChoiceFat32 = Color(0xFFF48FB1)
val ChoiceGpt = Color(0xFF9FA8DA)
val ChoiceMbr = Color(0xFFFFAB91)

private val Colors = darkColorScheme(
    primary = AccentBlue,
    onPrimary = Color(0xFF00243A),
    primaryContainer = AppBarBlue,
    onPrimaryContainer = Color.White,
    secondary = Coral,
    onSecondary = Color.White,
    secondaryContainer = Coral,
    onSecondaryContainer = Color.White,
    tertiary = AccentBlue,
    background = Background,
    onBackground = Color(0xFFEDEDF0),
    surface = Background,
    onSurface = Color(0xFFEDEDF0),
    surfaceVariant = Surface,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = Surface,
    surfaceContainerHigh = Color(0xFF2E2E31),
    surfaceContainerHighest = Color(0xFF353538),
    surfaceContainerLow = Color(0xFF222224),
    outline = Color(0xFF55555A),
    outlineVariant = Divider,
    error = Bad,
)

@Composable
fun PhoneDriveTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}

/** Colour of an image family; null = not known (the icon stays grey). */
fun familyColor(f: com.nikakvo.phonedrive.data.Family): Color? = when (f) {
    com.nikakvo.phonedrive.data.Family.WINDOWS -> WindowsBlue
    com.nikakvo.phonedrive.data.Family.LINUX -> LinuxYellow
    com.nikakvo.phonedrive.data.Family.DATA -> DataTeal
    com.nikakvo.phonedrive.data.Family.NONE -> null
}

/** One colour per hosting mode, used for the row, the chip, the status banner and the notification. */
fun modeColor(mode: com.nikakvo.phonedrive.usb.HostMode): Color = when (mode) {
    com.nikakvo.phonedrive.usb.HostMode.READ_ONLY -> Ok
    com.nikakvo.phonedrive.usb.HostMode.WRITABLE -> Warn
    com.nikakvo.phonedrive.usb.HostMode.CDROM -> CdPurple
}
