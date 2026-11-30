package dev.jarvis.assistant.net

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit

/** A throwaway test CA and a server certificate for [TestPki.SERVER_NAME], held in memory only. */
internal class TestPkiIdentity(
    val caCertificate: X509Certificate,
    val serverKey: PrivateKey,
    /** Server certificate first, then the CA certificate. */
    val serverChain: List<X509Certificate>,
)

/**
 * Test-only PKI for the tier R TLS harness (H1a-3b-2). It generates a throwaway CA and a server
 * certificate at test time by running the JDK's own keytool, so no key, keystore or certificate file
 * is ever tracked.
 *
 * Handling of key material:
 * - The generated files exist only inside a fresh temporary directory, only while keytool runs. They
 *   are loaded into memory and the directory is deleted, also when generation fails.
 * - The keystore password is random for every generation. It is passed to keytool through an
 *   environment variable, never as an argument, and is removed from any text this object reports.
 *
 * This is JDK TLS material for JVM tests. It shows nothing about Android or Conscrypt.
 */
internal object TestPki {
    const val SERVER_NAME = "api.example.test"

    private const val PASSWORD_ENV = "JARVIS_TEST_PKI_PW"
    private const val MAX_OUTPUT_CHARS = 4000
    private const val REAP_SECONDS = 10L

    /** The keytool that belongs to the JVM running the tests. It is never looked up on PATH. */
    fun defaultKeytool(): File = File(System.getProperty("java.home"), "bin/keytool" + executableSuffix())

    fun defaultTempParent(): File = File(System.getProperty("java.io.tmpdir"))

    fun executableSuffix(): String = if (System.getProperty("os.name").lowercase().contains("win")) ".exe" else ""

    /**
     * Generates a CA and a server certificate. The parameters other than the defaults exist so the
     * harness's own self-test can drive the failure paths; they are not reachable from main.
     *
     * @param commandLog if given, receives every keytool command line that was started.
     */
    fun generate(
        keytoolPath: File = defaultKeytool(),
        tempParent: File = defaultTempParent(),
        password: String = randomPassword(),
        stepTimeoutMillis: Long = 60_000L,
        commandLog: MutableList<List<String>>? = null,
    ): TestPkiIdentity {
        val dir = Files.createTempDirectory(tempParent.toPath(), "jarvis-test-pki-").toFile()
        var failure: Throwable? = null
        try {
            for (args in keytoolSteps()) runStep(keytoolPath, dir, password, stepTimeoutMillis, args, commandLog)
            return load(dir, password)
        } catch (t: Throwable) {
            failure = t
            throw t
        } finally {
            val deleted = dir.deleteRecursively()
            if (!deleted && failure == null) throw IllegalStateException("could not delete temporary PKI directory ${dir.path}")
        }
    }

    /** Removes every occurrence of [secret] from [text]. */
    fun redact(text: String, secret: String): String = if (secret.isEmpty()) text else text.replace(secret, "***")

    private fun randomPassword(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /** CA, server key pair, certificate request, CA-signed certificate, then the chain in the server keystore. */
    private fun keytoolSteps(): List<List<String>> {
        val keyAlgo = listOf("-keyalg", "RSA", "-keysize", "2048", "-sigalg", "SHA256withRSA")
        val validity = listOf("-startdate", "-1d", "-validity", "2")
        fun store(file: String) = listOf("-keystore", file, "-storetype", "PKCS12", "-storepass:env", PASSWORD_ENV)
        val san = listOf("-ext", "san=dns:$SERVER_NAME")
        return listOf(
            listOf("-genkeypair", "-alias", "ca") + keyAlgo + listOf("-dname", "CN=JARVIS test CA") +
                listOf("-ext", "bc:c=ca:true,pathlen:0", "-ext", "ku:c=keyCertSign,cRLSign") + validity +
                store("ca.p12") + listOf("-keypass:env", PASSWORD_ENV),
            listOf("-genkeypair", "-alias", "server") + keyAlgo + listOf("-dname", "CN=$SERVER_NAME", "-validity", "2") +
                store("server.p12") + listOf("-keypass:env", PASSWORD_ENV),
            listOf("-certreq", "-alias", "server", "-sigalg", "SHA256withRSA") + san +
                store("server.p12") + listOf("-file", "server.csr"),
            listOf("-gencert", "-alias", "ca", "-sigalg", "SHA256withRSA") + san +
                listOf("-ext", "eku=serverAuth", "-ext", "ku:c=digitalSignature,keyEncipherment") + validity +
                store("ca.p12") + listOf("-infile", "server.csr", "-outfile", "server.pem", "-rfc"),
            listOf("-exportcert", "-alias", "ca", "-rfc") + store("ca.p12") + listOf("-file", "ca.pem"),
            listOf("-importcert", "-alias", "ca", "-noprompt", "-file", "ca.pem") + store("server.p12"),
            listOf("-importcert", "-alias", "server", "-file", "server.pem") + store("server.p12"),
        )
    }

    /**
     * Runs one keytool command. The child's stdin is closed so it can never wait for input, its output
     * is drained on a second thread so a full pipe can never block it, it is killed and reaped if it
     * does not finish in time, and only its exit code decides success.
     */
    private fun runStep(
        keytool: File,
        dir: File,
        password: String,
        timeoutMillis: Long,
        args: List<String>,
        commandLog: MutableList<List<String>>?,
    ) {
        val command = listOf(keytool.path) + args
        commandLog?.add(command.toList())
        val builder = ProcessBuilder(command).directory(dir).redirectErrorStream(true)
        builder.environment()[PASSWORD_ENV] = password
        val process = try {
            builder.start()
        } catch (e: IOException) {
            throw IllegalStateException("cannot start keytool at ${keytool.path}: ${redact(e.message ?: "", password)}")
        }
        val step = args[0]
        val output = StringBuffer()
        val drainer = Thread {
            try {
                process.inputStream.bufferedReader().forEachLine { line ->
                    if (output.length < MAX_OUTPUT_CHARS) output.append(line).append('\n')
                }
            } catch (e: IOException) {
                // The stream closed because the process ended or was killed.
            }
        }
        drainer.isDaemon = true
        drainer.start()
        try {
            process.outputStream.close()
        } catch (e: IOException) {
            // The child may already have exited.
        }
        val finished = try {
            process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            killAndReap(process)
            Thread.currentThread().interrupt()
            throw IllegalStateException("keytool step $step was interrupted")
        }
        if (!finished) {
            val reaped = killAndReap(process)
            drainer.join(2000)
            throw IllegalStateException(
                "keytool step $step timed out after $timeoutMillis ms" + if (reaped) "" else "; the process did not terminate",
            )
        }
        drainer.join(5000)
        if (process.exitValue() != 0) {
            val text = redact(output.toString().trim(), password)
            throw IllegalStateException("keytool step $step failed with exit code ${process.exitValue()}: $text")
        }
    }

    private fun killAndReap(process: Process): Boolean {
        process.destroyForcibly()
        return try {
            process.waitFor(REAP_SECONDS, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    private fun load(dir: File, password: String): TestPkiIdentity {
        val chars = password.toCharArray()
        try {
            val store = KeyStore.getInstance("PKCS12")
            File(dir, "server.p12").inputStream().use { store.load(it, chars) }
            val key = store.getKey("server", chars) as? PrivateKey ?: throw IllegalStateException("server key is missing")
            val chain = store.getCertificateChain("server")?.map { it as X509Certificate }
                ?: throw IllegalStateException("server certificate chain is missing")
            val factory = CertificateFactory.getInstance("X.509")
            val ca = File(dir, "ca.pem").inputStream().use { factory.generateCertificate(it) as X509Certificate }
            check(chain.size == 2) { "expected a server certificate and the CA, found ${chain.size} certificates" }
            check(chain[1] == ca) { "the chain does not end in the generated CA" }
            return TestPkiIdentity(ca, key, chain)
        } finally {
            chars.fill('\u0000')
        }
    }
}
