package dev.jotnar.skald.l10n

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import dev.jotnar.skald.R
import java.util.Locale

/** De dónde salen los textos. En la app, de los recursos; los tests JVM ponen el suyo. */
interface Texts {
    fun string(id: Int, args: Array<out Any?>): String
    fun plural(id: Int, count: Int, args: Array<out Any?>): String
}

private class ResourceTexts(private val context: Context) : Texts {
    override fun string(id: Int, args: Array<out Any?>) =
        if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
    override fun plural(id: Int, count: Int, args: Array<out Any?>) = context.resources.getQuantityString(id, count, *args)
}

/**
 * Textos para todo el código, también fuera de Compose (modelos, servicio de reproducción, widget).
 * Se piden al momento, sin guardarlos: así siguen al idioma del sistema o al elegido para la app.
 */
object L10n {
    @Volatile lateinit var texts: Texts

    fun init(context: Context) {
        texts = ResourceTexts(context.applicationContext)
    }

    /** El idioma de los textos que se están mostrando, para que fechas y meses no salgan en otro. */
    val locale: Locale get() = Locale.forLanguageTag(str(R.string.locale_tag))
}

fun str(@StringRes id: Int, vararg args: Any?): String = L10n.texts.string(id, args)

/** Con [args] vacío, el número es el único argumento. */
fun plural(@PluralsRes id: Int, count: Int, vararg args: Any?): String =
    L10n.texts.plural(id, count, if (args.isEmpty()) arrayOf(count) else args)
