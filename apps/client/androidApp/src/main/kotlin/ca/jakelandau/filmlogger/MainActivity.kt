package ca.jakelandau.filmlogger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import ca.jakelandau.filmlogger.App
import ca.jakelandau.filmlogger.AndroidPlatform

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidPlatform.applicationContext = applicationContext
        setContent {
            App()
        }
    }
}
