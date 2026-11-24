package com.pedrowyu.rpm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.pedrowyu.rpm.data.TokenStore
import com.pedrowyu.rpm.service.PresenceService
import com.pedrowyu.rpm.ui.LoginScreen
import com.pedrowyu.rpm.ui.PresenceScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = TokenStore(this)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    var loggedIn by remember { mutableStateOf(store.get() != null) }
                    Surface(Modifier.safeDrawingPadding()) {
                        if (!loggedIn) {
                            LoginScreen(onToken = { store.save(it); loggedIn = true })
                        } else {
                            PresenceScreen(onLogout = {
                                PresenceService.stop(this@MainActivity)
                                store.clear()
                                loggedIn = false
                            })
                        }
                    }
                }
            }
        }
    }
}
