package dev.jotnar.skald.l10n

import dev.jotnar.skald.R
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** Los textos de res/[folder], sin Android, para los tests JVM. */
class TestTexts(private val folder: String = "values") : Texts {
    private fun elements(file: String, tag: String): List<Element> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$folder/$file"))
        val list = doc.getElementsByTagName(tag)
        return (0 until list.length).map { list.item(it) as Element }
    }

    /** Deshace el escapado de Android (comillas exteriores, \', \", \n). */
    private fun text(raw: String) = raw.removeSurrounding("\"").replace("\\n", "\n").replace(Regex("""\\(['"@?])"""), "$1")

    val strings = elements("strings.xml", "string").associate { it.getAttribute("name") to text(it.textContent) }
    val plurals = elements("plurals.xml", "plurals").associate { p ->
        val items = p.getElementsByTagName("item")
        p.getAttribute("name") to (0 until items.length).map { items.item(it) as Element }.associate { it.getAttribute("quantity") to text(it.textContent) }
    }

    private fun names(type: Class<*>) = type.fields.associate { it.getInt(null) to it.name }
    private val stringIds = names(R.string::class.java)
    private val pluralIds = names(R.plurals::class.java)

    override fun string(id: Int, args: Array<out Any?>): String {
        val s = strings.getValue(stringIds.getValue(id))
        return if (args.isEmpty()) s else s.format(*args)
    }

    override fun plural(id: Int, count: Int, args: Array<out Any?>): String =
        plurals.getValue(pluralIds.getValue(id)).getValue(if (count == 1) "one" else "other").format(*args)
}
