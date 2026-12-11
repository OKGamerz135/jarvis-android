package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** D-7R: the detector that tells the model what the user actually wrote. Pure logic; real inputs, real outputs. */
class LanguageDetectorTest {
    private fun d(t: String) = LanguageDetector.detect(t)

    @Test fun theMessageThatFailedOnTheDevice_isRomanizedMarathi() {
        val r = d("Tu mala chutiya vatto")
        assertEquals(Lang.MARATHI, r.lang); assertEquals(Script.LATIN, r.script); assertTrue(r.confident)
    }

    @Test fun romanizedMarathi() {
        for (t in listOf("mala khup bore hotay aaj", "tula kay vatta mhanje", "majha phone chalat nahi aahe", "kiti bavlat aahes tu"))
            assertEquals(t, Lang.MARATHI, d(t).lang)
    }

    @Test fun romanizedHindi() {
        for (t in listOf("mujhe nahi pata kya karna hai", "tu bahut bada pagal hai yaar", "kal ka plan kya hai bhai", "mera phone bohot slow hai"))
            assertEquals(t, Lang.HINDI, d(t).lang)
        assertEquals(Script.LATIN, d("mujhe nahi pata kya karna hai").script)
    }

    @Test fun devanagariHindiAndMarathi() {
        val hi = d("मुझे नहीं पता क्या करना है")
        assertEquals(Lang.HINDI, hi.lang); assertEquals(Script.DEVANAGARI, hi.script)
        val mr = d("मला काही कळत नाही, तू काय करतोस")
        assertEquals(Lang.MARATHI, mr.lang); assertEquals(Script.DEVANAGARI, mr.script)
    }

    @Test fun mixesWithEnglishAreFlaggedAndKeepTheirLanguage() {
        val hi = d("yaar mujhe this project ka deadline bahut stress de raha hai, what should I do")
        assertEquals(Lang.HINDI, hi.lang); assertTrue(hi.mixedWithEnglish)
        val mr = d("mala this meeting cancel karaychi aahe, can you help me with the mail")
        assertEquals(Lang.MARATHI, mr.lang); assertTrue(mr.mixedWithEnglish)
    }

    @Test fun plainEnglishIsNotIndic() {
        val r = d("Can you tell me what the weather is like and why it is so cold today")
        assertFalse(r.isIndic); assertEquals(Lang.ENGLISH, r.lang); assertTrue(r.confident)
    }

    @Test fun wordsBothLanguagesShareDoNotDecide() {
        assertFalse(d("nahi yaar").lang == Lang.MARATHI)
        assertFalse(d("nahi yaar").lang == Lang.HINDI)
    }

    @Test fun devanagariWithNoKnownWordIsStillIndicButUnsure() {
        val r = d("जेवण")
        assertTrue(r.isIndic); assertEquals(Script.DEVANAGARI, r.script); assertFalse(r.confident)
    }

    @Test fun noLettersMeansNothing() {
        assertEquals(Script.NONE, d("😂😂 123").script)
        assertNull(LanguageDetector.conversation(emptyList()))
        assertNull(LanguageDetector.conversation(listOf("  ")))
    }

    @Test fun aSingleEnglishWordOrShortReplyDoesNotEndTheConversationsLanguage() {
        for (short in listOf("ok", "lol", "thanks", "😂", "yes")) {
            val c = LanguageDetector.conversation(listOf("mala khup bore hotay aaj", "kay karu mala sang", short))
            assertNotNull(short, c); assertEquals(short, Lang.MARATHI, c!!.lang)
        }
    }

    @Test fun aClearEnglishMessageEndsTheIndicStyle() {
        val c = LanguageDetector.conversation(listOf("mala khup bore hotay aaj", "Okay now please explain how the internet works and why it is so fast"))
        assertEquals(Lang.ENGLISH, c!!.lang)
    }

    @Test fun theNewestClearMessageWinsOverEarlierOnes() {
        assertEquals(Lang.HINDI, LanguageDetector.conversation(listOf("mala khup bore hotay aaj", "mujhe nahi pata kya karna hai"))!!.lang)
        assertEquals(Lang.MARATHI, LanguageDetector.conversation(listOf("mujhe nahi pata kya karna hai", "mala khup bore hotay aaj"))!!.lang)
    }

    @Test fun scriptFollowsTheMessageNotTheLanguage() {
        assertEquals(Script.LATIN, d("tula kay vatta mhanje").script)
        assertEquals(Script.DEVANAGARI, d("तुला काय वाटतं").script)
        assertEquals(Script.MIXED, d("mala हे आवडलं नाही aahe").script)
    }

    @Test fun theSecondDeviceMessageIsMarathi() {
        val r = d("Tu jar real life madhe asta tar tujhi aai zhavli asti")
        assertEquals(Lang.MARATHI, r.lang); assertEquals(Script.LATIN, r.script); assertTrue(r.confident)
    }

    @Test fun everydayMarathiChatLinesAreMarathi() {
        for (t in listOf("kay re, kasa aahes", "udya bhetuya ka", "mala bhook lagli aahe", "aaj khup kantala aala aahe", "tu kuthe aahes aata", "majha phone hang hotoy"))
            assertEquals(t, Lang.MARATHI, d(t).lang)
    }

    @Test fun everydayHindiChatLinesAreHindi() {
        for (t in listOf("kya haal hai bhai", "aaj mera mood kharab hai", "tu kahan hai abhi", "mujhe bhook lagi hai yaar", "kal milte hain phir"))
            assertEquals(t, Lang.HINDI, d(t).lang)
    }

    // ---- D-8.2/8.3: base language of mixed messages (the personality and profanity policy follows it)

    @Test fun englishBaseWithAFewHindiWordsIsEnglishBase() {
        for (t in listOf(
            "honestly this is so stupid and I think it is broken, mujhe samajh nahi aa raha",
            "I really do not know what to do about this project yaar, mujhe kuch samajh nahi aa raha",
            "can you please tell me what the plan is for tomorrow, mujhe bhi chalna hai",
        )) { val r = d(t); assertTrue(t, r.isIndic && r.englishBase); assertFalse(r.indicBase) }
    }

    @Test fun hindiOrMarathiBaseWithAFewEnglishWordsStaysIndicBase() {
        for (t in listOf(
            "yaar mujhe this project ka deadline bahut stress de raha hai, what should I do",
            "mala ha meeting cancel karaychi aahe, tu mail la reply kar na",
            "bhai tu pura pagal hai, mujhe nahi pata kya karna hai",
            "aaj mera mood kharab hai yaar, kuch samajh nahi aa raha",
        )) { val r = d(t); assertTrue(t, r.indicBase); assertFalse(t, r.englishBase) }
    }

    @Test fun aMarathiOpenerFollowedByAFullEnglishRequestIsEnglishBase() {
        // Documented boundary: when most of the words are English function words the message is English-base, even with a Marathi start.
        assertTrue(d("mala this meeting cancel karaychi aahe, can you help me with the mail").englishBase)
    }

    @Test fun tiesAndUnclearMixesGoToTheIndicSide() {
        // roughly equal English and Hindi words: never English-base (the side that does not force profanity)
        assertFalse(d("bro this is so fucked up yaar, mujhe nahi pata kya karun").englishBase)
    }

    @Test fun pureEnglishAndPureIndicMessagesAreNeverEnglishBaseMixes() {
        assertFalse(d("Can you tell me what the weather is like and why it is so cold today").isIndic)
        assertFalse(d("mala khup bore hotay aaj").englishBase)
        assertFalse(d("मुझे नहीं पता क्या करना है").englishBase)
    }

    @Test fun baseIsKeptThroughAShortFollowUp() {
        val c = LanguageDetector.conversation(listOf("honestly this is so stupid and I think it is broken, mujhe samajh nahi aa raha", "ok"))
        assertTrue(c!!.englishBase)
        val h = LanguageDetector.conversation(listOf("aaj mera mood kharab hai yaar, kuch samajh nahi aa raha", "ok"))
        assertTrue(h!!.indicBase)
    }
}
