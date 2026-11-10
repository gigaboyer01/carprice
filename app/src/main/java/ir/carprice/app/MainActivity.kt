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

class MainActivity : ComponentActivity() {
    private val viewModel: ChatViewModel by viewModels {
        ChatViewModel.Factory(
            ChatRepository(ChatDatabase.open(applicationContext).dao()),
            getSharedPreferences("appearance", MODE_PRIVATE)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                CarPriceTheme(darkTheme = state.darkMode) {
                    ChatScreen(viewModel, state)
                }
            }
        }
    }
}
