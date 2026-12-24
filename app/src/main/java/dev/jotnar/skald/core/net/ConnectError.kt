package dev.jotnar.skald.core.net

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str

/** Errores de conexión con un mensaje listo para enseñar al usuario (la UI está en inglés). */
sealed class ConnectError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidUrl : ConnectError(str(R.string.enter_a_valid_server_address_like))
    class Unreachable(cause: Throwable) :
        ConnectError(str(R.string.cant_reach_the_server_check_the), cause)
    class NotThisServer(what: String) : ConnectError(str(R.string.that_address_doesnt_look_like, what))
    class WrongCredentials : ConnectError(str(R.string.wrong_username_or_password))
    class InvalidApiKey : ConnectError(str(R.string.that_api_key_isnt_valid))
    class ApiKeyUnsupported : ConnectError(str(R.string.this_server_doesnt_support_api_keys))
    class TokenAuthUnsupported : ConnectError(str(R.string.this_server_doesnt_accept_token_sign))
    class TooManyAttempts : ConnectError(str(R.string.too_many_attempts_wait_a_minute))
    class Server(detail: String) : ConnectError(str(R.string.the_server_said, detail))
}
