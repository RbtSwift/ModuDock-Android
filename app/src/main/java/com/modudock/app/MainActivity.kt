package com.modudock.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.modudock.app.net.ModuDockService
import com.modudock.app.ui.MainViewModel
import com.modudock.app.ui.ModuDockRoot
import com.modudock.app.ui.theme.LocalMdPalette
import com.modudock.app.ui.theme.ModuDockTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // A descoberta e a sessão vivem no serviço, mesmo com o app em segundo plano.
        ModuDockService.start(this)

        share(intent)

        setContent {
            val viewModel: MainViewModel = viewModel(
                factory = MainViewModel.factory(application as ModuDockApp),
            )
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            // Tema "Sistema" (padrão) acompanha o modo escuro do Android.
            ModuDockTheme(mode = settings.theme) {
                SystemBarsEffect()
                ModuDockRoot(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        share(intent)
    }

    /** Módulo 1 pelo menu "Compartilhar" do Android. */
    private fun share(intent: Intent?) {
        if (intent == null) return

        val repository = (application as ModuDockApp).repository

        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = stream(intent)
                if (uri != null) {
                    repository.sendFile(uri)
                } else {
                    val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!text.isNullOrBlank()) repository.sendText(text)
                }
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = streams(intent)
                if (uris.isNotEmpty()) repository.sendFiles(uris)
            }
        }
    }

    private fun stream(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }

    private fun streams(intent: Intent): List<Uri> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        }
}

@Composable
private fun SystemBarsEffect() {
    val view = LocalView.current
    val dark = LocalMdPalette.current.isDark

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
}
