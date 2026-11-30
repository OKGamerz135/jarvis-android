package dev.jarvis.assistant.net

import java.io.File
import java.security.GeneralSecurityException
import java.security.interfaces.RSAPublicKey
import java.util.Arrays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Self-test of the tier R test PKI (H1a-3b-2). It checks what the generated material is, that no file
 * is left behind, that two generations are independent, and that every failure path fails loudly,
 * cleans up and keeps the password out of the reported text. JVM evidence only.
 */
class TestPkiTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun generates_chain_with_the_documented_properties() {
        val commands = ArrayList<List<String>>()
        val secret = "pki-test-" + System.nanoTime()
        val id = TestPki.generate(tempParent = tmp.root, password = secret, commandLog = commands)

        val ca = id.caCertificate
        val leaf = id.serverChain[0]
        assertEquals(2, id.serverChain.size)
        assertEquals(ca, id.serverChain[1])
        // Issuer relations and signatures.
        assertEquals(ca.subjectX500Principal, ca.issuerX500Principal)
        assertEquals(ca.subjectX500Principal, leaf.issuerX500Principal)
        ca.verify(ca.publicKey)
        leaf.verify(ca.publicKey)
        // The CA is a CA that may not sign further CAs; the leaf is not a CA.
        assertEquals(0, ca.basicConstraints)
        assertEquals(-1, leaf.basicConstraints)
        assertTrue("CA must have keyCertSign", ca.keyUsage[5])
        // The leaf names exactly the test host (type 2 is a DNS name) and is for server authentication.
        assertEquals(listOf(listOf<Any>(2, TestPki.SERVER_NAME)), leaf.subjectAlternativeNames.map { it.toList() })
        assertTrue(leaf.extendedKeyUsage.contains("1.3.6.1.5.5.7.3.1"))
        // Key and signature algorithm.
        assertEquals(2048, (ca.publicKey as RSAPublicKey).modulus.bitLength())
        assertEquals(2048, (leaf.publicKey as RSAPublicKey).modulus.bitLength())
        assertEquals("SHA256withRSA", ca.sigAlgName)
        assertEquals("SHA256withRSA", leaf.sigAlgName)
        // Validity: valid now, and for no more than three days.
        val now = System.currentTimeMillis()
        for (c in listOf(ca, leaf)) {
            assertTrue("not yet valid", c.notBefore.time <= now)
            assertTrue("expired", c.notAfter.time > now)
            assertTrue("validity over three days", c.notAfter.time - c.notBefore.time <= 3L * 24 * 60 * 60 * 1000)
        }
        // keytool is the JVM's own, and the password never appears in any argument.
        assertEquals(7, commands.size)
        for (c in commands) {
            assertEquals(TestPki.defaultKeytool().path, c[0])
            assertFalse("a keytool argument contains the password", c.any { it.contains(secret) })
            assertTrue("password must come from the environment: ${c[1]}", c.contains("-storepass:env"))
        }
    }

    @Test
    fun generation_leaves_no_files_behind() {
        val parent = tmp.newFolder("pki-parent")
        TestPki.generate(tempParent = parent)
        assertEquals(emptyList<String>(), parent.list()!!.toList())

        // By default the files go to the system temporary directory, never into a source tree.
        val defaultParent = TestPki.defaultTempParent().canonicalFile
        assertEquals(File(System.getProperty("java.io.tmpdir")).canonicalFile, defaultParent)
        for (src in listOf(File("src"), File("app/src"))) {
            assertFalse(
                "default temp parent ${defaultParent.path} must not be inside ${src.canonicalPath}",
                defaultParent.path.startsWith(src.canonicalPath + File.separator),
            )
        }
    }

    @Test
    fun two_generations_are_independent() {
        val a = TestPki.generate(tempParent = tmp.root)
        val b = TestPki.generate(tempParent = tmp.root)
        assertFalse(Arrays.equals(a.caCertificate.encoded, b.caCertificate.encoded))
        assertFalse(Arrays.equals(a.caCertificate.publicKey.encoded, b.caCertificate.publicKey.encoded))
        assertFalse(Arrays.equals(a.serverKey.encoded, b.serverKey.encoded))
        // Neither CA vouches for the other's server certificate.
        assertThrows(GeneralSecurityException::class.java) { b.serverChain[0].verify(a.caCertificate.publicKey) }
        assertThrows(GeneralSecurityException::class.java) { a.serverChain[0].verify(b.caCertificate.publicKey) }
    }

    @Test
    fun generation_failure_fails_loudly_cleans_up_and_hides_the_password() {
        val secret = "pki-fail-" + System.nanoTime()
        val parent = tmp.newFolder("pki-failures")
        fun assertCleanFailure(expected: String, body: () -> Unit) {
            val e = assertThrows(IllegalStateException::class.java) { body() }
            val message = e.message ?: ""
            assertTrue("message must contain '$expected': $message", message.contains(expected))
            assertFalse("the password must not appear in the message", message.contains(secret))
            assertEquals("temporary files must be removed", emptyList<String>(), parent.list()!!.toList())
        }

        // 1. A tool that exits non-zero: the JVM launcher does not know keytool's options.
        val launcher = File(System.getProperty("java.home"), "bin/java" + TestPki.executableSuffix())
        assertCleanFailure("failed with exit code") {
            TestPki.generate(keytoolPath = launcher, tempParent = parent, password = secret)
        }
        // 2. A tool that does not exist.
        assertCleanFailure("cannot start keytool") {
            TestPki.generate(keytoolPath = File(parent.parentFile, "no-such-keytool"), tempParent = parent, password = secret)
        }
        // 3. A tool that cannot finish in time: a JVM cannot start in one millisecond.
        assertCleanFailure("timed out") {
            TestPki.generate(tempParent = parent, password = secret, stepTimeoutMillis = 1)
        }
        // 4. The redaction itself.
        assertEquals("a *** b ***", TestPki.redact("a $secret b $secret", secret))
        assertEquals("unchanged", TestPki.redact("unchanged", ""))
    }
}
