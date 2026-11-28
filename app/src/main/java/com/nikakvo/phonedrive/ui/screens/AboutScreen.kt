package com.nikakvo.phonedrive.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nikakvo.phonedrive.BuildConfig
import com.nikakvo.phonedrive.R

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(topBar = { PdTopBar("About", onBack = onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(120.dp))
            Text("PhoneDrive", style = MaterialTheme.typography.headlineSmall)
            Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Item("Developer", "Tears Burn (nikakvo)")
                Item("License", "MIT - open source")
                Item("Source code", "github.com/nikakvo/PhoneDrive")
                Item("Privacy", "No internet permission, no ads, no tracking, no data collection. Everything stays on the phone.")
                Item("Built with", "Kotlin, Jetpack Compose and Material 3 (Apache 2.0), libsu by topjohnwu (Apache 2.0), Jetpack DataStore (Apache 2.0)")
            }
        }
    }
}

@Composable
private fun Item(name: String, text: String) {
    Column {
        Text(name, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        Text(text)
    }
}
