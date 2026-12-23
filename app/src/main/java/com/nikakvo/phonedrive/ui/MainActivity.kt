package com.nikakvo.phonedrive.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.nikakvo.phonedrive.ui.screens.AboutScreen
import com.nikakvo.phonedrive.ui.screens.BootKeyScreen
import com.nikakvo.phonedrive.ui.screens.BusyDialog
import com.nikakvo.phonedrive.ui.screens.LocalSnackbar
import com.nikakvo.phonedrive.ui.screens.CreateImageScreen
import com.nikakvo.phonedrive.ui.screens.HelpScreen
import com.nikakvo.phonedrive.ui.screens.MainScreen
import com.nikakvo.phonedrive.ui.screens.SettingsScreen
import com.nikakvo.phonedrive.ui.screens.StartupScreen
import com.nikakvo.phonedrive.ui.screens.StatusScreen
import com.nikakvo.phonedrive.ui.theme.PhoneDriveTheme
import com.nikakvo.phonedrive.usb.UsbMonitor
import androidx.lifecycle.compose.collectAsStateWithLifecycle

enum class Screen { MAIN, STATUS, CREATE, SETTINGS, HELP, ABOUT, BOOTKEY }

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)

        // Started from a "Host <image>" home screen shortcut (not again after a rotation).
        if (savedInstanceState == null) vm.onShortcut(intent)

        setContent {
            PhoneDriveTheme {
                val startup by vm.startup.collectAsStateWithLifecycle()
                // Always opens on the main list (no remembering of the last screen across launches).
                var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
                // Help can be opened from the main screen, Settings and Boot key: Back returns to where it came from.
                var helpFrom by rememberSaveable { mutableStateOf(Screen.MAIN) }
                // A tapped "Host <image>" shortcut always shows the main screen with the result.
                val taps by vm.shortcutTaps.collectAsStateWithLifecycle()
                var tapsSeen by rememberSaveable { mutableStateOf(0) }
                LaunchedEffect(taps) { if (taps > tapsSeen) { tapsSeen = taps; screen = Screen.MAIN } }
                val go: (Screen) -> Unit = { if (it == Screen.HELP) helpFrom = screen; screen = it }
                val back: () -> Unit = {
                    screen = when (screen) {
                        Screen.HELP -> helpFrom
                        Screen.ABOUT -> Screen.SETTINGS
                        else -> Screen.MAIN
                    }
                }

                if (startup != Startup.READY) {
                    StartupScreen(startup, onRetry = { vm.retry(::restartProcess) })
                    return@PhoneDriveTheme
                }

                val snackbar = remember { SnackbarHostState() }
                LaunchedEffect(Unit) {
                    // Only the newest message: a new one replaces the one on screen (no queue of old results).
                    vm.messages.collectLatest {
                        snackbar.currentSnackbarData?.dismiss()
                        snackbar.showSnackbar(it)
                    }
                }
                val busy by vm.busy.collectAsStateWithLifecycle()

                BackHandler(enabled = screen != Screen.MAIN) { back() }
                CompositionLocalProvider(LocalSnackbar provides snackbar) {
                    when (screen) {
                        Screen.MAIN -> MainScreen(vm, go)
                        Screen.STATUS -> StatusScreen(vm, go, back)
                        Screen.BOOTKEY -> BootKeyScreen(vm, go, back)
                        Screen.CREATE -> CreateImageScreen(vm, back)
                        Screen.SETTINGS -> SettingsScreen(vm, go, back)
                        Screen.HELP -> HelpScreen(back)
                        Screen.ABOUT -> AboutScreen(back)
                    }
                }
                busy?.let { BusyDialog(it, vm::cancelBusy) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        vm.onShortcut(intent)
    }

    override fun onStart() {
        super.onStart()
        UsbMonitor.screenVisible(true)
    }

    override fun onStop() {
        UsbMonitor.screenVisible(false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (vm.startup.value == Startup.READY) vm.refresh()
    }

    /** Starts MainActivity in a new process (see MainViewModel.retry): KernelSU/SukiSU grant root per process start. */
    private fun restartProcess() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        finishAffinity()
        Process.killProcess(Process.myPid())
    }
}
