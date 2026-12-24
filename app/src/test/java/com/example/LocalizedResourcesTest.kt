package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LocalizedResourcesTest {
    private val positionalArgument = Regex("%([1-9]\\d*\\$[0-9]*[a-zA-Z])|%%")

    @Test fun everyLanguageHasTheSameKeysAndPlaceholders() {
        val res = generateSequence(File(checkNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .flatMap { sequenceOf(it.resolve("src/main/res"), it.resolve("app/src/main/res")) }
            .first { it.resolve("values/strings.xml").isFile }
        val baseline = read(res.resolve("values"))
        val translations = res.listFiles().orEmpty().filter {
            it.isDirectory && it.name.matches(Regex("values-(?:[a-z]{2,3}(?:-r[A-Z]{2})?|b\\+[^-]+)"))
        }
        assertTrue(translations.any { it.name == "values-it" })
        for (folder in translations) {
            val strings = read(folder)
            assertEquals(folder.name, baseline.keys, strings.keys)
            for ((key, forms) in strings) {
                val expected = baseline.getValue(key)
                assertTrue("${folder.name}: $key has no fallback form", forms.containsKey("other"))
                for ((quantity, text) in forms) {
                    assertEquals(
                        "${folder.name}: $key/$quantity",
                        arguments(expected[quantity] ?: expected.getValue("other")),
                        arguments(text),
                    )
                }
            }
        }
        baseline.values.flatMap { it.values }.forEach { arguments(it) }
    }

    private fun arguments(text: String): List<String> {
        val args = positionalArgument.findAll(text).map { it.value }.toList()
        assertTrue("Use numbered arguments in $text", '%' !in positionalArgument.replace(text, ""))
        return args.sorted()
    }

    private fun read(folder: File): Map<String, Map<String, String>> = buildMap {
        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        for (file in folder.listFiles().orEmpty().filter { it.extension == "xml" }) {
            val nodes = parser.parse(file).documentElement.childNodes
            for (i in 0 until nodes.length) {
                val node = nodes.item(i) as? Element ?: continue
                val key = "${node.tagName}/${node.getAttribute("name")}"
                val forms = when (node.tagName) {
                    "string" -> mapOf("other" to node.textContent)
                    "plurals" -> {
                        val items = node.getElementsByTagName("item")
                        (0 until items.length).map { items.item(it) as Element }
                            .associate { it.getAttribute("quantity") to it.textContent }
                    }
                    else -> continue
                }
                check(put(key, forms) == null) { "Duplicate resource $key in $folder" }
            }
        }
    }
}
