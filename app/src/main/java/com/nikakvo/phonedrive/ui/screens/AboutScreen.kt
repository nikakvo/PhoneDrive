package com.nikakvo.phonedrive.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nikakvo.phonedrive.BuildConfig
import com.nikakvo.phonedrive.R
import kotlinx.coroutines.launch

private const val DEV_URL = "https://github.com/nikakvo"
private const val REPO_URL = "https://github.com/nikakvo/PhoneDrive"
private const val LICENSE_URL = "$REPO_URL/blob/main/LICENSE"
private const val RELEASES_URL = "$REPO_URL/releases/latest"

/**
 * Links open in the user's own browser. PhoneDrive itself has no internet permission and never goes online,
 * so "Check for new release" only opens the latest release page.
 */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val uri = LocalUriHandler.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val open: (String) -> Unit = { url ->
        runCatching { uri.openUri(url) }.onFailure {
            scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar("No browser found to open $url") }
        }
    }

    Scaffold(
        topBar = { PdTopBar("About", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(120.dp))
            Text("PhoneDrive", style = MaterialTheme.typography.headlineSmall)
            Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.fillMaxWidth()) {
                Item("Check for new release", "Opens the latest release on GitHub in your browser") { open(RELEASES_URL) }
                Item("Developer", "Tears Burn (nikakvo)") { open(DEV_URL) }
                Item("Source code", "github.com/nikakvo/PhoneDrive") { open(REPO_URL) }
                Item("License", "MIT - open source") { open(LICENSE_URL) }
                Item("Privacy", "No internet permission, no ads, no tracking, no data collection. Everything stays on the phone.")
                Item("Built with", "Kotlin, Jetpack Compose and Material 3 (Apache 2.0), libsu by topjohnwu (Apache 2.0), Jetpack DataStore (Apache 2.0), Apache Commons Compress (Apache 2.0), XZ for Java (0BSD), zstd-jni (BSD 2-Clause)")
            }
        }
    }
}

/** One About row. With [onClick] the whole row is tappable and shows an "opens outside" icon. */
@Composable
private fun Item(name: String, text: String, onClick: (() -> Unit)? = null) {
    val base = Modifier.fillMaxWidth()
    Row(
        (if (onClick != null) base.clickable(onClick = onClick) else base).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text(text)
        }
        if (onClick != null) {
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open in browser",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
    }
}
