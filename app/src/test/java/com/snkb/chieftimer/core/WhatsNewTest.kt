package com.snkb.chieftimer.core

import com.snkb.chieftimer.update.WhatsNew
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsNewTest {
    private val multi = """
        **Chief Timer v4.5.1**
        - English line

        <details>
        <summary>Português</summary>
        <!-- lang:pt -->
        **Chief Timer v4.5.1**
        - Linha em português
        <!-- /lang:pt -->
        </details>

        <details>
        <summary>हिन्दी</summary>
        <!-- lang:hi -->
        - हिन्दी पंक्ति
        <!-- /lang:hi -->
        </details>

        <details>
        <summary>Русский</summary>
        <!-- lang:ru -->
        - Русская строка
        <!-- /lang:ru -->
        </details>
    """.trimIndent()

    @Test
    fun extractsExactLanguageBlock() {
        val pt = WhatsNew.localizeBody(multi, "pt-BR")
        assertTrue(pt.contains("Linha em português"))
        assertFalse(pt.contains("English line"))
        assertFalse(pt.contains("<details>"))

        val hi = WhatsNew.localizeBody(multi, "hi")
        assertEquals("- हिन्दी पंक्ति", hi)

        val ru = WhatsNew.localizeBody(multi, "ru")
        assertEquals("- Русская строка", ru)
    }

    @Test
    fun englishFallbackStripsForeignDetailsBlocks() {
        val en = WhatsNew.localizeBody(multi, "en-US")
        assertTrue(en.contains("English line"))
        assertFalse(en.contains("<details>"))
        assertFalse(en.contains("Linha em português"))
        assertFalse(en.contains("Русская строка"))
    }

    @Test
    fun plainBodyStaysUnchanged() {
        val plain = "## Release\n- Simple bullet"
        assertEquals(plain, WhatsNew.localizeBody(plain, "pt"))
    }
}
