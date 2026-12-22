package io.bigmoeonedge.app

import io.bigmoeonedge.app.chat.AnswerLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One plain system prompt per language; a conversation keeps its language (ChatScreen starts anew on a switch). */
class AnswerLanguageTest {
    @Test
    fun eachLanguageAsksForItselfAlone() {
        val names = mapOf(AnswerLanguage.HINDI to "Hindi", AnswerLanguage.HINGLISH to "Hinglish", AnswerLanguage.ENGLISH to "English")
        for ((l, name) in names) {
            assertTrue(l.system, l.system.contains(name))
            // A prompt naming the other languages read as a translation task on the phone.
            for ((other, otherName) in names) if (other != l && otherName != "Hindi") assertTrue(l.system, !l.system.contains("$otherName:"))
            assertEquals(l, AnswerLanguage.ofSystem(l.system))
        }
        assertNull(AnswerLanguage.ofSystem("You are a helpful assistant."))
    }

    @Test
    fun aTestBuildsLanguageTagIsNotShown() {
        assertEquals("Paani kyon behta hai?", AnswerLanguage.shown("Paani kyon behta hai?\n\n[Answer in Hindi]"))
        val own = "Translate this: [Answer in French]"
        assertEquals(own, AnswerLanguage.shown(own))
    }
}
