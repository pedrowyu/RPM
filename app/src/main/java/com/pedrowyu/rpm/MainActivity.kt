package com.pedrowyu.rpm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.pedrowyu.rpm.data.DiscordApi
import com.pedrowyu.rpm.data.DiscordUser
import com.pedrowyu.rpm.data.TokenStore
import com.pedrowyu.rpm.service.PresenceService
import com.pedrowyu.rpm.ui.HomeScreen
import com.pedrowyu.rpm.ui.TokenLoginScreen
import com.pedrowyu.rpm.ui.WelcomeScreen
import com.pedrowyu.rpm.ui.theme.RpmColors
import com.pedrowyu.rpm.ui.theme.RpmTheme
import kotlinx.coroutines.CancellationException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val store = TokenStore(this)
        com.pedrowyu.rpm.ui.I18n.iniciar(this)
        ligarUltimoSePedido(intent)
        setContent { RpmTheme { RpmApp(store) } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        ligarUltimoSePedido(intent)
    }

    /** Veio do bloco das configurações rápidas: liga o último status do Custom. */
    private fun ligarUltimoSePedido(i: android.content.Intent?) {
        if (i?.getBooleanExtra(EXTRA_LIGAR_ULTIMO, false) != true) return
        i.removeExtra(EXTRA_LIGAR_ULTIMO)
        val prefs = com.pedrowyu.rpm.data.Prefs(this)
        val ultimo = prefs.ultimo ?: return
        if (TokenStore(this).get() == null) return
        PresenceService.start(this, ultimo.toActivity(prefs.appId))
    }

    companion object {
        const val EXTRA_LIGAR_ULTIMO = "rpm_ligar_ultimo"
    }
}

private enum class Screen { Welcome, TokenLogin, Home }

@Composable
private fun RpmApp(store: TokenStore) {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(if (store.get() != null) Screen.Home else Screen.Welcome) }
    var siteLogin by remember { mutableStateOf(false) }
    var user by remember { mutableStateOf<DiscordUser?>(null) }

    val onToken: (String) -> Unit = { token ->
        store.save(DiscordApi.limparToken(token))
        screen = Screen.Home
    }
    val logout: () -> Unit = {
        PresenceService.stop(context)
        store.clear()
        user = null
        screen = Screen.Welcome
    }

    LaunchedEffect(screen) {
        if (screen == Screen.Home && user == null) {
            val token = store.get() ?: return@LaunchedEffect
            if (token == TokenStore.LOCAL) return@LaunchedEffect   // sem login: não há conta para buscar
            try {
                user = DiscordApi.me(token)
            } catch (e: DiscordApi.InvalidToken) {
                logout()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }
    }

    BackHandler(enabled = screen != Screen.Welcome && screen != Screen.Home) {
        screen = Screen.Welcome
    }

    // Login pelo site do Discord: janela própria, fora das telas animadas.
    if (siteLogin) {
        com.pedrowyu.rpm.ui.WebLoginDialog(
            onClose = { siteLogin = false },
            onToken = { siteLogin = false; onToken(it) },
        )
    }

    // Surface define a cor padrão do texto (branco) para todas as telas.
    Surface(Modifier.fillMaxSize(), color = RpmColors.Bg, contentColor = RpmColors.Text) {
        AnimatedContent(
            targetState = screen,
            transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(200)) },
            label = "screen",
        ) { s ->
            when (s) {
                Screen.Welcome -> WelcomeScreen(
                    onSiteLogin = { siteLogin = true },
                    onSemLogin = { store.save(TokenStore.LOCAL); screen = Screen.Home },
                    onTokenLogin = { screen = Screen.TokenLogin },
                )
                Screen.TokenLogin -> TokenLoginScreen(onBack = { screen = Screen.Welcome }, onToken = onToken)
                Screen.Home -> HomeScreen(user = user, onLogout = logout)
            }
        }
    }
}
