package ir.carprice.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import ir.carprice.app.data.ChatDatabase
import ir.carprice.app.data.ChatRepository
import ir.carprice.app.theme.CarPriceTheme
import ir.carprice.app.ui.ChatScreen
import ir.carprice.app.ui.ChatViewModel
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {
    private val viewModel: ChatViewModel by viewModels {
        ChatViewModel.Factory(
            ChatRepository(ChatDatabase.open(applicationContext).dao()),
            getSharedPreferences("appearance", MODE_PRIVATE)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                CarPriceTheme(darkTheme = state.darkMode) {
                    val barColor = MaterialTheme.colorScheme.background.toArgb()
                    SideEffect {
                        window.statusBarColor = barColor
                        window.navigationBarColor = barColor
                        WindowCompat.getInsetsController(window, window.decorView).apply {
                            isAppearanceLightStatusBars = !state.darkMode
                            isAppearanceLightNavigationBars = !state.darkMode
                        }
                    }
                    Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
                        ChatScreen(viewModel, state)
                    }
                }
            }
        }
    }
}
