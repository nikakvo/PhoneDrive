package com.nikakvo.phonedrive.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Dark, minimal look: near-black ground, cards a step lighter, one cyan accent. Green, orange and purple stay
// the hosting modes; blue, yellow and teal the image families.
val Accent = Color(0xFF4DD0E1)
val OnAccent = Color(0xFF062A30)
/** Accent-tinted fill for selected chips and the current menu item, with [OnAccentSoft] text on it. */
val AccentSoft = Color(0xFF12313A)
val OnAccentSoft = Color(0xFFB9F0F7)
val Background = Color(0xFF0B0E0D)
val Surface = Color(0xFF141817)
val Divider = Color(0xFF232A29)
val TextSecondary = Color(0xFF9AA3A1)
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
    primary = Accent,
    onPrimary = OnAccent,
    primaryContainer = AccentSoft,
    onPrimaryContainer = OnAccentSoft,
    secondary = Accent,
    onSecondary = OnAccent,
    secondaryContainer = AccentSoft,
    onSecondaryContainer = OnAccentSoft,
    tertiary = Accent,
    background = Background,
    onBackground = Color(0xFFE8ECEA),
    surface = Background,
    onSurface = Color(0xFFE8ECEA),
    surfaceVariant = Surface,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = Surface,
    surfaceContainerHigh = Color(0xFF181D1C),
    surfaceContainerHighest = Color(0xFF1F2524),
    surfaceContainerLow = Color(0xFF111413),
    surfaceContainerLowest = Background,
    outline = Color(0xFF3A4240),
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
