package io.bigmoeonedge.app

import androidx.compose.ui.text.font.FontWeight
import io.bigmoeonedge.app.ui.streamingMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The paragraph still being written shows formatted, without its markdown marks. */
class StreamingMarkdownTest {
    private fun boldRanges(s: String) = streamingMarkdown(s).spanStyles
        .filter { it.item.fontWeight == FontWeight.SemiBold }.map { it.start until it.end }

    @Test
    fun boldLosesItsMarks() {
        val a = streamingMarkdown("**मानसून** हवाएँ आती हैं")
        assertEquals("मानसून हवाएँ आती हैं", a.text)
        assertEquals(listOf(0 until 6), boldRanges("**मानसून** हवाएँ आती हैं"))
    }

    @Test
    fun anUnclosedBoldRunsToTheEnd() {
        assertEquals("1. सौर ऊर्जा", streamingMarkdown("1. **सौर ऊर्जा").text)
        assertTrue(boldRanges("1. **सौर ऊर्जा").single().last == "1. सौर ऊर्जा".length - 1)
    }

    @Test
    fun headingsAndBullets() {
        assertEquals("Monsoon\n• Hawa\n• Barish", streamingMarkdown("## Monsoon\n- Hawa\n* Barish").text)
        assertEquals(listOf(0 until 7), boldRanges("## Monsoon\n- Hawa"))
    }

    @Test
    fun plainTextIsUntouched() {
        val s = "Chai banane ke liye paani ubaalo, phir patti daalo."
        assertEquals(s, streamingMarkdown(s).text)
        assertTrue(boldRanges(s).isEmpty())
    }
}
