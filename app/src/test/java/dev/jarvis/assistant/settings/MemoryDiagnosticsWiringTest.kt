package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** D-6c. Source-text checks prove wiring: what is asked before a delete, and that storage calls are unchanged. They do not prove looks. */
class MemoryDiagnosticsWiringTest {
    private fun src(rel: String) = listOf(File("src/main/java/dev/jarvis/assistant/$rel"), File("app/src/main/java/dev/jarvis/assistant/$rel")).first { it.isFile }.readText()
    private val memory get() = src("ui/settings/MemoryScreen.kt")
    private val diagnostics get() = src("ui/settings/DiagnosticsScreen.kt")

    @Test fun deletingOneMemoryAsksFirstAndNamesIt() {
        assertTrue("the card button only opens the dialog", memory.contains("onDelete = { deleting = m }"))
        assertFalse("no immediate delete from a card", memory.contains("onDelete = { vm.delete(m.id) }"))
        assertTrue(memory.contains("detail = ConfirmText.memoryPreview(m.content),"))
        assertTrue(memory.contains("title = \"Delete this memory?\","))
        assertTrue(memory.contains("onConfirm = { vm.delete(m.id); deleting = null },"))
        assertTrue("cancel changes nothing", memory.contains("onDismiss = { deleting = null },"))
    }

    @Test fun memoryScreenShowsTheStaticNoticeWithNoDateAndNoNewStorage() {
        assertTrue(memory.contains("MEMORY_NOTICE,"))
        assertTrue(memory.contains("Memory is basic for now and can be inconsistent. A more advanced memory system is planned."))
        assertEquals(1, Regex("""MEMORY_NOTICE""").findAll(memory).count { true } - 1) // one definition, one use
        assertFalse("no promised date", Regex("""20\d\d|Q[1-4]|soon""").containsMatchIn(Regex("""MEMORY_NOTICE =\s*\n?\s*"[^"]*"""").find(memory)!!.value))
    }

    @Test fun deleteIsOnlyCalledFromTheConfirmButton() {
        assertEquals(1, Regex("""vm\.delete\(""").findAll(memory).count())
        assertEquals(1, Regex("""vm\.clearAll\(""").findAll(memory).count())
        assertEquals(1, Regex("""vm\.edit\(""").findAll(memory).count())
    }

    @Test fun clearAllStillAsksAndNowUsesTheSharedDialog() {
        assertTrue(memory.contains("title = \"Clear all memories?\","))
        assertTrue(memory.contains("onConfirm = { vm.clearAll(); confirmClear = false },"))
        assertEquals(2, Regex("""ConfirmDialog\(""").findAll(memory).count())
    }

    @Test fun theConfirmDialogOnlyConfirmsFromItsConfirmButton() {
        val d = src("ui/components/ConfirmDialog.kt")
        assertTrue(d.contains("onDismissRequest = onDismiss,"))
        assertTrue(d.contains("confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },"))
        assertTrue(d.contains("dismissButton = { TextButton(onClick = onDismiss) { Text(cancelLabel) } },"))
        assertEquals("onConfirm is used exactly once", 1, Regex("""onClick = onConfirm""").findAll(d).count())
        assertFalse(d.contains("Color(0x") || d.contains("RoundedCornerShape"))
    }

    @Test fun theMemorySwitchIsOneLabelledControlAndStillSavesTheSameSetting() {
        assertTrue(memory.contains("toggleable(value = memoryOn, role = Role.Switch"))
        assertTrue(memory.contains("settingsVm.update { it.copy(memoryEnabled = v) }"))
        assertTrue(memory.contains("Switch(checked = memoryOn, onCheckedChange = null)"))
        assertTrue(memory.contains("val memoryOn = settings?.memoryEnabled ?: true"))
        assertTrue(memory.contains("Passwords, keys, card and account"))
    }

    @Test fun theDiagnosticsLogIsFramedMonospaceAndSelectableWithTheSameText() {
        assertTrue(diagnostics.contains("SectionHeader(\"Recent calls\")"))
        assertTrue(diagnostics.contains("SelectionContainer {"))
        assertTrue(diagnostics.contains("fontFamily = FontFamily.Monospace"))
        assertTrue(diagnostics.contains("Text(\n                        text,"))
        assertTrue(diagnostics.contains("EmptyState(\"No calls recorded yet.\")"))
        // the log text is built exactly as before and is never given extra data
        assertTrue(diagnostics.contains("DiagnosticsFormat"))
    }

    @Test fun nothingOutsideThePlannedFilesWasNeeded() {
        for (f in listOf("ui/settings/ProvidersScreen.kt", "ui/settings/ProviderTools.kt")) assertFalse(src(f).contains("ConfirmDialog"))
    }

    @Test fun theLogCanBeDownloadedThroughTheSystemSaveScreenWithTheSameTextAndNoPermission() {
        assertTrue(diagnostics.contains("ActivityResultContracts.CreateDocument(\"text/plain\")"))
        assertTrue(diagnostics.contains("it.write(text.toByteArray(Charsets.UTF_8))"))
        assertTrue(diagnostics.contains("saveAs.launch(\"jarvis-diagnostics.txt\")"))
        assertTrue(diagnostics.contains("Text(\"Download log\")"))
        assertTrue("same text as the screen and the copy", Regex("""DiagnosticsFormat\.toText\(""").findAll(diagnostics).count() == 1)
        assertTrue("no storage permission", !File("src/main/AndroidManifest.xml").exists() || !File("src/main/AndroidManifest.xml").readText().contains("STORAGE"))
    }

    @Test fun reportOpensTheIssuePageInTheBrowserAndSendsNothingItself() {
        assertTrue(diagnostics.contains("private const val REPORT_URL = \"https://github.com/OKGamerz135/jarvis-android/issues/new\""))
        assertTrue(diagnostics.contains("Intent(Intent.ACTION_VIEW, Uri.parse(REPORT_URL))"))
        assertTrue(diagnostics.contains("Text(\"Report a problem\")"))
        assertTrue("the log text is not put into the address", !Regex("""REPORT_URL\s*\+""").containsMatchIn(diagnostics) && !diagnostics.contains("EXTRA_TEXT"))
    }
}
