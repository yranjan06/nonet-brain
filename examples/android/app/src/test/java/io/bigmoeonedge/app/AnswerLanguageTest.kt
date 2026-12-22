package io.bigmoeonedge.app

import io.bigmoeonedge.app.chat.AnswerLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The answer language travels as a tag at the end of each message, and the person never sees it. */
class AnswerLanguageTest {
    @Test
    fun theTagGoesLastAndComesOffForDisplay() {
        for (l in AnswerLanguage.values()) {
            val sent = l.ask("Bharat mein monsoon kaise aata hai?  ")
            assertTrue(sent, sent.endsWith("[Answer in ${l.tag}]"))
            assertEquals("Bharat mein monsoon kaise aata hai?", AnswerLanguage.shown(sent))
        }
    }

    @Test
    fun wordsThatOnlyLookLikeATagStay() {
        val own = "Translate this: [Answer in French]"
        assertEquals(own, AnswerLanguage.shown(own))
        val middle = "[Answer in English] is what I typed, then more"
        assertEquals(middle, AnswerLanguage.shown(middle))
    }

    @Test
    fun oneSystemPromptNamesEveryLanguage() {
        for (l in AnswerLanguage.values()) assertTrue(l.tag, AnswerLanguage.SYSTEM.contains("${l.tag}:"))
    }
}
