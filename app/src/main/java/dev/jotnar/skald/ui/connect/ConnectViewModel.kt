package dev.jotnar.skald.ui.connect

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.jotnar.skald.core.net.ConnectError
import dev.jotnar.skald.core.net.Probe
import dev.jotnar.skald.core.net.ServerRoutes
import dev.jotnar.skald.core.net.ServerUrl
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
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

@OptIn(FlowPreview::class)
class ConnectViewModel(
    val kind: ServerKind,
    private val service: AccountService,
    accounts: AccountStore,
    private val routes: ServerRoutes,
    private val imported: (suspend (ServerKind) -> dev.jotnar.skald.data.backup.ServerRef?)? = null,
) : ViewModel() {
    /** Dirección de casa (la principal). */
    var url by mutableStateOf("")
    /** Dirección de fuera (p. ej. Tailscale), opcional. */
    var away by mutableStateOf("")
    /** Si responde cada dirección (null = sin probar todavía o vacía). */
    var homeProbe by mutableStateOf<Probe?>(null)
        private set
    var awayProbe by mutableStateOf<Probe?>(null)
        private set
    private var savedUser = ""
    private var savedApiKey = false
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
                    url = it.url.trimEnd('/'); away = it.awayUrl?.trimEnd('/').orEmpty()
                    username = it.username; useApiKey = it.useApiKey; editing = true
                }
                ServerKind.Audiobookshelf -> accounts.audiobookshelf.first()?.let {
                    url = it.url.trimEnd('/'); away = it.awayUrl?.trimEnd('/').orEmpty()
                    username = it.username; editing = true
                }
            }
            // Sin cuenta, pero con una copia importada: dirección y usuario de la copia (la contraseña la escribe el usuario).
            if (!editing) imported?.invoke(kind)?.let { r ->
                url = r.url.trimEnd('/'); away = r.awayUrl?.trimEnd('/').orEmpty(); username = r.username; useApiKey = r.useApiKey
            }
            savedUser = username; savedApiKey = useApiKey
        }
        // Cada dirección se prueba sola un momento después de dejar de escribir (solo llama a la raíz).
        viewModelScope.launch {
            snapshotFlow { url }.debounce(700).collectLatest { homeProbe = null; homeProbe = ServerUrl.normalize(it)?.let { u -> routes.probe(u) } }
        }
        viewModelScope.launch {
            snapshotFlow { away }.debounce(700).collectLatest { awayProbe = null; awayProbe = it.takeIf { a -> a.isNotBlank() }?.let(ServerUrl::normalize)?.let { u -> routes.probe(u) } }
        }
    }

    /** Cuenta guardada en la que solo cambiaron las direcciones: se guarda sin volver a iniciar sesión. */
    private val addressesOnly get() = editing && secret.text.isEmpty() && username == savedUser && useApiKey == savedApiKey

    val canSubmit get() = url.isNotBlank() && secret.text.isNotEmpty() && (useApiKey || username.isNotBlank()) &&
        state !is ConnectState.Working && state !is ConnectState.Connected

    /** "Continue": ya probado, o la cuenta guardada sin cambios, o datos completos para conectar. */
    val canContinue get() = state is ConnectState.Connected || canSubmit ||
        (editing && (!dirty || addressesOnly) && url.isNotBlank() && secret.text.isEmpty() && state !is ConnectState.Working)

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
            !canSubmit && addressesOnly -> saveAddresses(onDone)
            else -> connect(onDone = onDone)
        }
    }

    fun confirmCleartext() {
        if (pendingSave) pendingDone?.let { saveAddresses(it, cleartextConfirmed = true) } else connect(cleartextConfirmed = true, onDone = pendingDone)
    }

    /** Http sin cifrar hacia una dirección pública, en cualquiera de las dos. */
    private fun publicCleartext(): String? =
        listOfNotNull(ServerUrl.normalize(url), away.takeIf { it.isNotBlank() }?.let(ServerUrl::normalize))
            .firstOrNull { ServerUrl.needsCleartextWarning(it) }?.host

    private var pendingSave = false

    private fun connect(cleartextConfirmed: Boolean = false, onDone: (() -> Unit)?) {
        pendingDone = onDone
        proceeding = onDone != null
        val base = ServerUrl.normalize(url)
        if (base == null) { fail(ConnectError.InvalidUrl().message!!); return }
        pendingSave = false
        if (away.isNotBlank() && ServerUrl.normalize(away) == null) { fail(ConnectError.InvalidUrl().message!!); return }
        if (!cleartextConfirmed) publicCleartext()?.let { state = ConnectState.ConfirmCleartext(it); return }
        state = ConnectState.Working
        viewModelScope.launch {
            try {
                val summary = when (kind) {
                    ServerKind.Music -> {
                        val a = service.connectMusicServer(url, username, secret.text.toString(), useApiKey, away)
                        listOfNotNull(
                            a.serverType.replaceFirstChar { it.uppercase() } + " " + a.serverVersion,
                            "OpenSubsonic".takeIf { a.extensions.isNotEmpty() && away.isBlank() },
                            usingLabel(),
                        ).joinToString(" · ")
                    }
                    ServerKind.Audiobookshelf -> listOfNotNull(
                        "Audiobookshelf " + service.connectAudiobookshelf(url, username, secret.text.toString(), away).serverVersion,
                        usingLabel(),
                    ).joinToString(" · ")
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
                fail(e.message ?: str(R.string.couldnt_connect))
            } catch (e: Exception) {
                fail(str(R.string.couldnt_connect_2, e.message ?: e.javaClass.simpleName))
            }
        }
    }

    /** Con dos direcciones, cuál respondió para conectar. */
    private fun usingLabel(): String? = when {
        away.isBlank() -> null
        homeProbe?.ok == false && awayProbe?.ok == true -> str(R.string.using_away_address)
        else -> str(R.string.using_home_address)
    }

    private fun saveAddresses(onDone: () -> Unit, cleartextConfirmed: Boolean = false) {
        val base = ServerUrl.normalize(url)
        if (base == null || (away.isNotBlank() && ServerUrl.normalize(away) == null)) { fail(ConnectError.InvalidUrl().message!!); return }
        pendingDone = onDone; pendingSave = true
        if (!cleartextConfirmed) publicCleartext()?.let { state = ConnectState.ConfirmCleartext(it); return }
        proceeding = true
        state = ConnectState.Working
        viewModelScope.launch {
            try {
                service.saveAddresses(kind == ServerKind.Music, url, away)
                dirty = false
                state = ConnectState.Connected(listOfNotNull(str(R.string.addresses_saved), usingLabel()).joinToString(" · "))
                delay(700)
                proceeding = false
                onDone()
            } catch (e: ConnectError) {
                fail(e.message ?: str(R.string.couldnt_connect))
            }
        }
    }

    private fun fail(message: String) { proceeding = false; state = ConnectState.Failed(message, ++attempts) }
}
