package dev.jarvis.assistant.chat.drafts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Layer: the real file store with a fake cipher. Proves file behaviour only, not real encryption or the Keystore. */
class FileDraftStoreTest {
    private val dir: File = Files.createTempDirectory("drafts").toFile()
    private val crypto = FakeCrypto()
    private val store = FileDraftStore(dir, crypto)

    private fun rec(id: String, rev: Long, text: String = "text-$id-$rev", intent: SendIntent? = null) =
        DraftRecord(id, "orig-$id", "last-$id", 100, 200 + rev, rev, text, intent)

    @Test fun aSavedDraftRoundTripsWithAllFields() {
        val r = rec("d1", 3, "héllo\nworld 😀", SendIntent("m1", "c1", 999))
        assertEquals(WriteResult.Written, store.write(r))
        assertEquals(StoredDraft.Readable(r), store.read("d1"))
        assertEquals(listOf<StoredDraft>(StoredDraft.Readable(r)), store.list())
    }

    @Test fun optionalIdsMayBeAbsent() {
        val r = DraftRecord("d1", null, null, 1, 2, 1, "x")
        store.write(r)
        assertEquals(StoredDraft.Readable(r), store.read("d1"))
    }

    @Test fun onlyTheTextIsEncryptedAndThePlainTextIsNeverOnDisk() {
        val secret = "my very private sentence"
        store.write(rec("d1", 1, secret))
        val all = dir.walkTopDown().filter { it.isFile }.toList()
        assertEquals(1, all.size)
        assertTrue(all.single().name.endsWith(".draft"))
        assertFalse(String(all.single().readBytes(), Charsets.ISO_8859_1).contains(secret))
        assertFalse(String(all.single().readBytes(), Charsets.UTF_8).contains("private"))
    }

    @Test fun theDraftIdIsTheAuthenticatedData() {
        store.write(rec("d1", 1))
        store.read("d1")
        assertEquals(listOf("d1"), crypto.encryptAads.toList())
        assertEquals(listOf("d1"), crypto.decryptAads.toList())
    }

    @Test fun anEncryptedTextCannotBeSwappedIntoAnotherRecord() {
        store.write(rec("a", 1, "AAA"))
        store.write(rec("b", 1, "BBB"))
        // The file of "a" is copied over the file of "b": its embedded id no longer matches its name.
        Files.copy(File(dir, "a.draft").toPath(), File(dir, "b.draft").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        assertEquals(StoredDraft.Unreadable("b", temporary = false), store.read("b"))
    }

    @Test fun aWriteIsAtomicAndLeavesNoTemporaryFile() {
        store.write(rec("d1", 1))
        store.write(rec("d1", 2))
        assertEquals(listOf("d1.draft"), dir.list()!!.toList())
        assertEquals(2L, (store.read("d1") as StoredDraft.Readable).record.revision)
    }

    @Test fun aLeftoverTemporaryFileOfADraftIsCleanedButOtherFilesAreNot() {
        File(dir, "zzz.draft.tmp").writeText("leftover")
        File(dir, "keep.json").writeText("someone else's")
        store.write(rec("d1", 1))
        assertFalse(File(dir, "zzz.draft.tmp").exists())
        assertTrue(File(dir, "keep.json").exists())
    }

    @Test fun aWriteOlderThanTheStoredRevisionIsDropped() {
        store.write(rec("d1", 5, "newest"))
        assertEquals(WriteResult.Dropped(DropReason.STALE, 5), store.write(rec("d1", 4, "older")))
        assertEquals("newest", (store.read("d1") as StoredDraft.Readable).record.text)
    }

    @Test fun aWriteOfTheSameRevisionIsAllowed() {
        store.write(rec("d1", 5, "first"))
        assertEquals(WriteResult.Written, store.write(rec("d1", 5, "same revision")))
    }

    @Test fun aRemovedDraftCannotBeRecreatedByALateWrite() {
        store.write(rec("d1", 1))
        store.remove("d1")
        assertNull(store.read("d1"))
        assertEquals(WriteResult.Dropped(DropReason.REMOVED), store.write(rec("d1", 99, "late")))
        assertTrue(dir.draftFiles().isEmpty())
    }

    @Test fun manyLateWritesRacingARemovalNeverRecreateTheFile() {
        store.write(rec("d1", 1))
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(8)
        try {
            val writers = (2..40).map { rev -> pool.submit { start.await(); store.write(rec("d1", rev.toLong())) } }
            val remover = pool.submit { start.await(); store.remove("d1") }
            start.countDown()
            remover.get(10, TimeUnit.SECONDS)
            writers.forEach { it.get(10, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
        }
        // Whatever the interleaving, once the removal has run no write may bring the file back.
        assertTrue(dir.draftFiles().isEmpty())
        assertNull(store.read("d1"))
    }

    @Test fun removingIsRepeatableAndOnlyTouchesThatRecord() {
        store.write(rec("a", 1))
        store.write(rec("b", 1))
        store.remove("a")
        store.remove("a")
        store.remove("never-existed")
        assertEquals(listOf("b.draft"), dir.draftFiles().map { it.name })
    }

    @Test fun aFailedEncryptionWritesNothingAtAll() {
        crypto.encryptFails = DraftKeyUnavailableException("keystore down")
        val r = store.write(rec("d1", 1, "must not be written anywhere"))
        assertTrue(r is WriteResult.Failed)
        assertTrue("no file of any kind", dir.walkTopDown().none { it.isFile })
    }

    @Test fun aFailedReplaceKeepsTheOldVersionComplete() {
        store.write(rec("d1", 1, "old"))
        crypto.encryptFails = DraftKeyUnavailableException("down")
        store.write(rec("d1", 2, "new"))
        crypto.encryptFails = null
        assertEquals("old", (store.read("d1") as StoredDraft.Readable).record.text)
    }

    @Test fun aCorruptFileIsKeptAndListedAsUnreadable() {
        File(dir, "bad.draft").writeBytes(byteArrayOf(1, 2, 3))
        assertEquals(listOf<StoredDraft>(StoredDraft.Unreadable("bad", temporary = false)), store.list())
        assertTrue("never deleted by listing", File(dir, "bad.draft").exists())
    }

    @Test fun aTruncatedFileIsUnreadableNotAPartialDraft() {
        store.write(rec("d1", 1, "complete text"))
        val f = File(dir, "d1.draft")
        f.writeBytes(f.readBytes().dropLast(3).toByteArray())
        assertEquals(StoredDraft.Unreadable("d1", temporary = false), store.read("d1"))
        assertTrue(f.exists())
    }

    @Test fun aNewerFormatVersionIsKeptAsUnreadable() {
        store.write(rec("d1", 1))
        val f = File(dir, "d1.draft")
        val b = f.readBytes()
        b[7] = 9 // the version int follows the 4-byte magic
        f.writeBytes(b)
        assertEquals(StoredDraft.Unreadable("d1", temporary = false), store.read("d1"))
    }

    @Test fun aKeyThatIsOnlyUnavailableNowGivesATemporaryUnreadableAndKeepsTheFile() {
        store.write(rec("d1", 1))
        crypto.decryptFails = DraftKeyUnavailableException("later")
        assertEquals(StoredDraft.Unreadable("d1", temporary = true), store.read("d1"))
        assertTrue(File(dir, "d1.draft").exists())
        crypto.decryptFails = null
        assertTrue(store.read("d1") is StoredDraft.Readable)
    }

    @Test fun aKeyThatCanNeverDecryptGivesAPermanentUnreadableButNeverDeletesTheFile() {
        store.write(rec("d1", 1))
        crypto.decryptFails = DraftUnreadableException("key invalidated")
        assertEquals(StoredDraft.Unreadable("d1", temporary = false), store.read("d1"))
        assertTrue(File(dir, "d1.draft").exists())
    }

    @Test fun anUnreadableDraftDoesNotHideReadableOnes() {
        store.write(rec("a", 1))
        File(dir, "b.draft").writeBytes(byteArrayOf(9))
        store.write(rec("c", 1))
        val ids = store.list().map { it.id }
        assertEquals(listOf("a", "b", "c"), ids)
        assertTrue(store.list()[1] is StoredDraft.Unreadable)
    }

    @Test fun anIdCannotEscapeTheFolder() {
        store.write(rec("../../evil", 1))
        assertTrue(dir.draftFiles().all { it.parentFile == dir })
        assertEquals(1, dir.draftFiles().size)
    }

    @Test fun theStoreNeverTouchesAnotherFolder() {
        val chats = Files.createTempDirectory("chats").toFile()
        File(chats, "c1.json").writeText("{\"conversation\":true}")
        store.write(rec("d1", 1))
        store.remove("d1")
        assertEquals(listOf("c1.json"), chats.list()!!.toList())
        assertEquals("{\"conversation\":true}", File(chats, "c1.json").readText())
    }
}
