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
    /** [title]: "Connected"; [summary]: servidor y versión ("Navidrome 0.65.0 · OpenSubsonic"). */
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
    /** El usuario cambió algo tras cargar la cuenta guardada. */
    private var dirty = false
    /** La conexión en curso la lanzó "Continue" (seguir al terminar) y no "Test". */
    var proceeding by mutableStateOf(false)
        private set
    private var pendingDone: (() -> Unit)? = null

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

    /** "Continue": ya probado, o la cuenta guardada sin cambios, o datos completos para conectar. */
    val canContinue get() = state is ConnectState.Connected || canSubmit ||
        (editing && !dirty && secret.text.isEmpty() && state !is ConnectState.Working)

    fun edited() {
        dirty = true
        if (state is ConnectState.Failed || state is ConnectState.Connected) state = ConnectState.Editing
    }

    fun dismissCleartext() { state = ConnectState.Editing; proceeding = false }

    /** "Test": conecta y guarda, y se queda en la pantalla mostrando el resultado. */
    fun test() = connect(onDone = null)

    /** "Continue": sigue si ya está conectado (o no cambió nada); si no, conecta primero. */
    fun proceed(onDone: () -> Unit) {
        when {
            state is ConnectState.Connected -> onDone()
            !canSubmit && editing && !dirty -> onDone()
            else -> connect(onDone = onDone)
        }
    }

    fun confirmCleartext() = connect(cleartextConfirmed = true, onDone = pendingDone)

    private fun connect(cleartextConfirmed: Boolean = false, onDone: (() -> Unit)?) {
        pendingDone = onDone
        proceeding = onDone != null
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
                            "OpenSubsonic".takeIf { a.extensions.isNotEmpty() },
                        ).joinToString(" · ")
                    }
                    ServerKind.Audiobookshelf -> "Audiobookshelf " + service.connectAudiobookshelf(url, username, secret.text.toString()).serverVersion
                }
                secret.clearText()
                editing = true; dirty = false
                state = ConnectState.Connected(summary)
                if (onDone != null) {
                    delay(700) // deja ver la marca de "conectado" antes de seguir
                    proceeding = false
                    onDone()
                }
            } catch (e: ConnectError) {
                fail(e.message ?: "Couldn't connect")
            } catch (e: Exception) {
                fail("Couldn't connect: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    private fun fail(message: String) { proceeding = false; state = ConnectState.Failed(message, ++attempts) }
}
