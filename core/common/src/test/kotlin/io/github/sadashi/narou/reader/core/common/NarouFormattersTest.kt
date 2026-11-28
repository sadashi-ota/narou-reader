package io.github.sadashi.narou.reader.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

class NarouFormattersTest {
    @Test
    fun `normalize api timestamp drops seconds and uses slashes`() {
        assertEquals("2026/11/28 09:05", NarouDateNormalizer.normalize("2026-11-28 09:05:42"))
    }

    @Test
    fun `normalize html revision timestamp extracts date and time`() {
        assertEquals("2026/11/29 18:30", NarouDateNormalizer.normalize("2026/11/29 18:30 改稿"))
    }

    @Test
    fun `normalize japanese date format`() {
        assertEquals("2026/01/03 04:09", NarouDateNormalizer.normalize("2026年1月3日 4時09分"))
    }

    @Test
    fun `normalize ncode trims and lowercases`() {
        assertEquals("n1234ab", NcodeNormalizer.normalize(" N1234AB "))
    }
}
