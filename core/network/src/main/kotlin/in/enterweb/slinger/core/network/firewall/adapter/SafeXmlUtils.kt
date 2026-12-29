package `in`.enterweb.slinger.core.network.firewall.adapter

import java.net.URLEncoder
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

internal object SafeXmlUtils {
    fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    fun encodeUrlComponent(input: String): String =
        URLEncoder.encode(input, Charsets.UTF_8.name()).replace("+", "%20")

    fun createHardenedDocumentBuilderFactory(): DocumentBuilderFactory =
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isXIncludeAware = false
            isExpandEntityReferences = false
            val features = listOf(
                XMLConstants.FEATURE_SECURE_PROCESSING to true,
                "http://apache.org/xml/features/disallow-doctype-decl" to true,
                "http://xml.org/sax/features/external-general-entities" to false,
                "http://xml.org/sax/features/external-parameter-entities" to false,
                "http://apache.org/xml/features/nonvalidating/load-external-dtd" to false
            )
            for ((feature, value) in features) {
                try {
                    setFeature(feature, value)
                } catch (_: Exception) {
                    // Some Android XML parser implementations omit optional Apache features
                }
            }
        }
}
