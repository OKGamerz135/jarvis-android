package dev.jarvis.assistant.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class StartupDecisionTest {
    @Test
    fun noSavedIdIsAColdLaunch() {
        assertEquals(StartupMode.ColdLaunch, StartupDecision.decide(null))
    }

    @Test
    fun aSavedIdRestoresExactlyThatConversation() {
        assertEquals(StartupMode.Restore("abc-123"), StartupDecision.decide("abc-123"))
    }

    @Test
    fun blankIdsAreAColdLaunchNotAnIdToRestore() {
        for (blank in listOf("", " ", "   ", "\t", "\n")) {
            assertEquals("blank <$blank>", StartupMode.ColdLaunch, StartupDecision.decide(blank))
        }
    }

    @Test
    fun thePlaceholderIdIsAColdLaunchNotAnIdToRestore() {
        assertEquals(StartupMode.ColdLaunch, StartupDecision.decide(PENDING_ID))
        assertEquals(StartupMode.ColdLaunch, StartupDecision.decide("pending"))
    }

    @Test
    fun idsThatMerelyContainOrResemblethePlaceholderAreRestored() {
        assertEquals(StartupMode.Restore("pending-1"), StartupDecision.decide("pending-1"))
        assertEquals(StartupMode.Restore("Pending"), StartupDecision.decide("Pending"))
    }

    @Test
    fun theCanonicalKeyAndPlaceholderAreExactlyAsDocumented() {
        assertEquals("active_conversation", ACTIVE_CONVERSATION_KEY)
        assertEquals("pending", PENDING_ID)
    }

    @Test
    fun thePlaceholderConstantMatchesTheRunnersInitialState() {
        // Guards against drift: the runner's initial conversation id is the id that must never be saved.
        assertEquals(PENDING_ID, ChatUiState().conversation.id)
        assertFalse(ChatUiState().loaded)
    }
}
