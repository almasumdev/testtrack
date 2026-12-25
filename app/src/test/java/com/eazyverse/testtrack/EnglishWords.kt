package com.eazyverse.testtrack

import com.eazyverse.testtrack.domain.WordSource
import com.eazyverse.testtrack.domain.Words
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The app's English, read straight from res/values, for tests that run without Android.
 *
 * Making one puts it in [Words], so a test class that reaches any text starts with
 * `private val words = EnglishWords()`.
 */
class EnglishWords : WordSource {
    override val locale: Locale = Locale.ENGLISH

    init {
        Words.source = this
    }

    override fun text(id: Int): String = strings[id] ?: error("No English string for id $id")

    override fun quantity(
        id: Int,
        count: Int,
    ): String {
        val forms = plurals[id] ?: error("No English plural for id $id")
        return forms[if (count == 1) "one" else "other"] ?: forms.getValue("other")
    }

    private companion object {
        val strings = HashMap<Int, String>()
        val plurals = HashMap<Int, Map<String, String>>()

        init {
            val stringIds = ids(R.string::class.java)
            val pluralIds = ids(R.plurals::class.java)
            // A unit test runs in the module's own folder.
            val files = File("src/main/res/values").listFiles { file -> file.extension == "xml" }
            checkNotNull(files) { "src/main/res/values not found from ${File("").absolutePath}" }
            files.forEach { file ->
                val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
                elements(document.documentElement, "string").forEach { string ->
                    stringIds[name(string)]?.let { strings[it] = android(string.textContent) }
                }
                elements(document.documentElement, "plurals").forEach { plural ->
                    pluralIds[name(plural)]?.let { id ->
                        plurals[id] = elements(plural, "item").associate { it.getAttribute("quantity") to android(it.textContent) }
                    }
                }
            }
        }

        fun ids(kind: Class<*>): Map<String, Int> = kind.fields.associate { it.name to it.getInt(null) }

        fun name(element: Element): String = element.getAttribute("name").replace('.', '_')

        fun elements(
            parent: Element,
            tag: String,
        ): List<Element> {
            val found = parent.getElementsByTagName(tag)
            return (0 until found.length).map { found.item(it) as Element }
        }

        /** A value as Android would hand it out: escapes read, quotes dropped, loose space squeezed. */
        fun android(raw: String): String {
            val out = StringBuilder()
            var quoted = false
            var space = false
            var at = 0
            while (at < raw.length) {
                val char = raw[at++]
                if (!quoted && char.isWhitespace()) {
                    space = out.isNotEmpty()
                    continue
                }
                if (space) out.append(' ')
                space = false
                when {
                    char == '"' -> quoted = !quoted
                    char != '\\' || at == raw.length -> out.append(char)
                    else ->
                        when (val escaped = raw[at++]) {
                            'n' -> out.append('\n')
                            't' -> out.append('\t')
                            'u' -> {
                                out.append(raw.substring(at, at + 4).toInt(16).toChar())
                                at += 4
                            }
                            else -> out.append(escaped)
                        }
                }
            }
            return out.toString()
        }
    }
}
