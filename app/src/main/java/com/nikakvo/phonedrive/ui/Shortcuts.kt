package com.nikakvo.phonedrive.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import com.nikakvo.phonedrive.R
import com.nikakvo.phonedrive.data.ImageFile
import com.nikakvo.phonedrive.usb.HostMode

/**
 * Home screen shortcuts "Host <image>". The shortcut opens PhoneDrive with the image and the mode; PhoneDrive
 * hosts it and shows the main screen. MainActivity is exported (launcher), so the intent carries a random token
 * kept in the settings: an intent from another app without it is ignored, so no other app can make PhoneDrive
 * host something.
 */
object Shortcuts {
    const val ACTION_HOST = "com.nikakvo.phonedrive.action.HOST"
    const val EXTRA_PATH = "path"
    const val EXTRA_MODE = "mode"
    const val EXTRA_TOKEN = "token"

    private fun manager(context: Context) = context.getSystemService(ShortcutManager::class.java)

    fun supported(context: Context): Boolean = manager(context)?.isRequestPinShortcutSupported == true

    private fun id(rootPath: String, mode: HostMode) = "host|${mode.name}|$rootPath"

    /** Asks the launcher to pin the shortcut. False when the launcher does not support pinned shortcuts. */
    fun pin(context: Context, img: ImageFile, mode: HostMode, token: String): Boolean {
        val m = manager(context) ?: return false
        if (!m.isRequestPinShortcutSupported) return false
        val intent = Intent(ACTION_HOST).setClass(context, MainActivity::class.java)
            .putExtra(EXTRA_PATH, img.rootPath)
            .putExtra(EXTRA_MODE, mode.name)
            .putExtra(EXTRA_TOKEN, token)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val name = img.name.substringBeforeLast('.').ifEmpty { img.name }
        val info = ShortcutInfo.Builder(context, id(img.rootPath, mode))
            .setShortLabel(name.take(25))
            .setLongLabel("Host $name (${mode.short})".take(80))
            .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()
        return runCatching { m.requestPinShortcut(info, null) }.getOrDefault(false)
    }

    /** Greys out the pinned shortcuts of an image that was renamed or deleted (tapping them shows [why]). */
    fun disableFor(context: Context, rootPath: String, why: String) {
        val m = manager(context) ?: return
        runCatching {
            val ids = m.pinnedShortcuts.map { it.id }.filter { it.endsWith("|$rootPath") && it.startsWith("host|") }
            if (ids.isNotEmpty()) m.disableShortcuts(ids, why)
        }
    }

    /** Request from a shortcut: (root path, mode), or null when the intent is not a valid PhoneDrive shortcut. */
    fun parse(intent: Intent?, token: String): Pair<String, HostMode>? {
        if (intent?.action != ACTION_HOST) return null
        if (token.isEmpty() || intent.getStringExtra(EXTRA_TOKEN) != token) return null
        val path = intent.getStringExtra(EXTRA_PATH)?.takeIf { it.startsWith("/data/media/") && !it.contains("/../") }
            ?: return null
        val mode = HostMode.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MODE) } ?: return null
        return path to mode
    }
}
