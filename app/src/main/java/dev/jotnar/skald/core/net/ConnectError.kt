package dev.jotnar.skald.core.net

/** Errores de conexión con un mensaje listo para enseñar al usuario (la UI está en inglés). */
sealed class ConnectError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidUrl : ConnectError("Enter a valid server address, like http://192.168.1.10:4533")
    class Unreachable(cause: Throwable) :
        ConnectError("Can't reach the server. Check the address and that you're on the same network or VPN.", cause)
    class NotThisServer(what: String) : ConnectError("That address doesn't look like $what.")
    class WrongCredentials : ConnectError("Wrong username or password.")
    class InvalidApiKey : ConnectError("That API key isn't valid.")
    class ApiKeyUnsupported : ConnectError("This server doesn't support API keys. Use your username and password.")
    class TokenAuthUnsupported : ConnectError("This server doesn't accept token sign-in.")
    class TooManyAttempts : ConnectError("Too many attempts. Wait a minute and try again.")
    class Server(detail: String) : ConnectError("The server said: $detail")
}
