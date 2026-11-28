package io.github.sadashi.narou.reader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.sadashi.narou.reader.core.ui.theme.NarouReaderTheme
import io.github.sadashi.narou.reader.navigation.NarouNavHost
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NarouReaderTheme {
                NarouNavHost(appVersion = BuildConfig.VERSION_NAME)
            }
        }
    }
}
