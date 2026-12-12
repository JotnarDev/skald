package dev.jotnar.skald.ui.connect

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.jotnar.skald.core.net.ConnectError
import dev.jotnar.skald.core.net.ServerUrl
import dev.jotnar.skald.data.sources.AccountService
import dev.jotnar.skald.data.sources.AccountStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class ServerKind { Music, Audiobookshelf }

sealed interface ConnectState {
    data object Editing : ConnectState
    data object Working : ConnectState
    /** HTTP sin cifrar hacia una dirección pública: hay que confirmar. */
    data class ConfirmCleartext(val host: String) : ConnectState
    data class Failed(val message: String, val attempt: Int) : ConnectState
    data class Connected(val summary: String) : ConnectState
}

class ConnectViewModel(
    val kind: ServerKind,
    private val service: AccountService,
    accounts: AccountStore,
) : ViewModel() {
    var url by mutableStateOf("")
    var username by mutableStateOf("")
    /** Contraseña o API key. Solo vive en memoria hasta guardarla cifrada. */
    val secret = TextFieldState()
    var useApiKey by mutableStateOf(false)
    var state by mutableStateOf<ConnectState>(ConnectState.Editing)
        private set
    /** true si se está editando una cuenta ya guardada. */
    var editing by mutableStateOf(false)
        private set
    private var attempts = 0

    init {
        // Si ya hay cuenta, se rellenan dirección y usuario (nunca el secreto).
        viewModelScope.launch {
            when (kind) {
                ServerKind.Music -> accounts.musicServer.first()?.let {
                    url = it.url.trimEnd('/'); username = it.username; useApiKey = it.useApiKey; editing = true
                }
                ServerKind.Audiobookshelf -> accounts.audiobookshelf.first()?.let {
                    url = it.url.trimEnd('/'); username = it.username; editing = true
                }
            }
        }
    }

    val canSubmit get() = url.isNotBlank() && secret.text.isNotEmpty() && (useApiKey || username.isNotBlank()) &&
        state !is ConnectState.Working && state !is ConnectState.Connected

    fun edited() { if (state is ConnectState.Failed) state = ConnectState.Editing }

    fun dismissCleartext() { state = ConnectState.Editing }

    fun connect(cleartextConfirmed: Boolean = false, onDone: () -> Unit) {
        val base = ServerUrl.normalize(url)
        if (base == null) { fail(ConnectError.InvalidUrl().message!!); return }
        if (!cleartextConfirmed && ServerUrl.needsCleartextWarning(base)) {
            state = ConnectState.ConfirmCleartext(base.host); return
        }
        state = ConnectState.Working
        viewModelScope.launch {
            try {
                val summary = when (kind) {
                    ServerKind.Music -> {
                        val a = service.connectMusicServer(url, username, secret.text.toString(), useApiKey)
                        listOfNotNull(
                            a.serverType.replaceFirstChar { it.uppercase() } + " " + a.serverVersion,
                            "synced lyrics".takeIf { "songLyrics" in a.extensions },
                        ).joinToString(" · ")
                    }
                    ServerKind.Audiobookshelf -> "Audiobookshelf " + service.connectAudiobookshelf(url, username, secret.text.toString()).serverVersion
                }
                secret.clearText()
                state = ConnectState.Connected(summary)
                delay(1100) // deja ver la confirmación antes de seguir
                onDone()
            } catch (e: ConnectError) {
                fail(e.message ?: "Couldn't connect")
            } catch (e: Exception) {
                fail("Couldn't connect: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    private fun fail(message: String) { state = ConnectState.Failed(message, ++attempts) }
}
