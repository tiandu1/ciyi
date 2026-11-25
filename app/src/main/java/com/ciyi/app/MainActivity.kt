package com.ciyi.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import com.ciyi.app.ui.AppRoot
import com.ciyi.app.ui.CiyiTheme
import com.ciyi.app.ui.MainViewModel
import com.ciyi.app.ui.resolveDark

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mode = vm.settings.themeMode
            // 系统栏图标颜色要跟随应用主题，而不是系统深色开关
            val dark = mode.resolveDark()
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            CiyiTheme(mode, vm.settings.accentMode) {
                AppRoot(vm)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshLight()
    }
}
