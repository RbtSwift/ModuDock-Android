package com.modudock.app

import android.app.Activity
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

        setContent {
            val viewModel: MainViewModel = viewModel(
                factory = MainViewModel.factory(application as ModuDockApp),
            )
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            ModuDockTheme(mode = settings.theme) {
                SystemBarsEffect()
                ModuDockRoot(viewModel)
            }
        }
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
