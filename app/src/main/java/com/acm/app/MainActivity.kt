package com.acm.app

import android.app.KeyguardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    companion object { const val ACTION_ADD = "com.acm.app.QUICK_ADD" }

    private val vm: AppVM by viewModels()
    private lateinit var prefs: Prefs
    private var locked by mutableStateOf(false)
    var skipLock = false

    private val authLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) locked = false
    }

    private fun sysDark() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun applyBars(dark: Boolean) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AColor.TRANSPARENT, AColor.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(AColor.TRANSPARENT, AColor.TRANSPARENT) { dark })
    }

    private fun handleIntent(i: Intent?) {
        when (i?.action) {
            ACTION_ADD -> vm.requestAdd = true
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { vm.prefillShared(it); vm.requestAdd = true }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs.get(this)
        locked = prefs.lock
        applySecure(prefs.secure)
        applyBars(when (prefs.mode) { 1 -> false; 2, 3 -> true; else -> sysDark() })
        Jobs.sync(this)
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val dark = when (prefs.mode) { 1 -> false; 2, 3 -> true; else -> isSystemInDarkTheme() }
            LaunchedEffect(dark) { applyBars(dark) }
            CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                AccoraTheme(dark, prefs.accent, prefs.font, prefs.mode == 3) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        if (locked && prefs.lock) LockScreen { authenticate() } else AppRoot(vm)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        if (prefs.lock && !skipLock) locked = true
        skipLock = false
    }

    fun canLock() = getSystemService(KeyguardManager::class.java).isDeviceSecure

    fun applySecure(on: Boolean) {
        if (on) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    private fun authenticate() {
        val i = getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent("Accora", "Unlock to continue")
        if (i == null) locked = false else authLauncher.launch(i)
    }
}
