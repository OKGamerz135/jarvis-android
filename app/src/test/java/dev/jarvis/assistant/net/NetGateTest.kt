package dev.jarvis.assistant.net

import java.io.File
import java.security.MessageDigest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Tier N. Static gates over the source text of the files listed in the manifest below:
 * one AddressPolicy implementation, no OkHttp or android imports in the pure files, none of the
 * banned wording, and none of the identifiers that would name a test bypass.
 *
 * These read source files. They fail loudly if the files cannot be found, so a bad working
 * directory can never turn them into passes. They are textual: they catch the patterns described
 * in each test and nothing else. The scope is the manifest files only. A stage that adds files to
 * net/ extends the manifest on purpose, with its own approval.
 *
 * Structure. Each gate is a function over a root directory and returns findings of the form
 * (gate, rule, file, detail). The live tests below run the gates over the real main source root and
 * require no findings. The same functions can be pointed at any other root.
 *
 * Known limitation, unchanged. [stripComments] is a regular-expression pass. It does not know about
 * string literals, so a "//" inside a string literal is treated as the start of a comment and the
 * rest of that line is dropped before the code-based gates (N11, N31, N33) look at it. The five
 * files contain no such string today. This stage documents the limitation and does not change it.
 *
 * Roles. The manifest holds two roles. A PURE file may import no android type (N31, exercised by
 * f04 and f14). An ANDROID file may import android types but no okhttp3 or okio (N35, exercised by
 * f15). Nothing beyond these import rules is checked about a file's role.
 *
 * N39. Two checks on the configuration seam, both over code lines (see [codeLines]).
 * (1) Shape pin: the normalized code of GuardConfig.kt must equal [guardConfigGolden].
 * (2) Naming census: GuardConfig and ProductionGuardConfig may be named only in net/GuardConfig.kt;
 * NetworkStateSource only in net/NetworkSnapshot.kt, net/AndroidNetworkSnapshot.kt and
 * net/GuardConfig.kt; AddressPolicy only in net/AddressPolicy.kt and net/GuardConfig.kt. The census
 * is deliberately conservative: a string literal, a trailing comment or an unstarred block-comment
 * line that names one of these types is reported. Own-line comments and starred KDoc are not.
 * Reflection, test sources and run-time behavior are not covered.
 *
 * Maintenance of the golden and the allow-lists. A mismatch is always a stop-and-review condition.
 * Never regenerate or accept a new golden automatically. Any update needs, in this order:
 * a comparison against A2 section 4 (the four allowed differences: address policy, resolver, trust
 * factory, network-state source); an explanation of the structural difference; and separate owner
 * approval. The stage plan lists the new golden in full beside the old one, each allow-list
 * addition as an exact path with a reason, the fixtures changed or added, and the test arithmetic.
 * A new GuardConfig member that is not one of the four allowed differences means stop. The change
 * lands in the same commit as the main-code change. Allow-lists stay exact paths and are never
 * relaxed by deletion or wildcard. Fixtures derive their configuration from the clean tree.
 */
class NetGateTest {

    /** A gate result: which gate, which rule inside it, which file, and a readable detail. */
    private data class Finding(val gate: String, val rule: String, val file: String, val detail: String)

    /** Stable rule identifiers. */
    private object RuleId {
        const val N11_COUNT = "N11.implementer-count"
        const val N11_POLICY_NAME = "N11.policy-name"
        const val N11_SOURCE_FLOOR = "N11.source-floor"
        const val N31_IMPORT = "N31.import"
        const val N31_NAMED_IN_CODE = "N31.named-in-code"
        const val N32_BANNED_PHRASE = "N32.banned-phrase"
        const val N33_BYPASS_NAME = "N33.bypass-name"
        const val N33_LOOPBACK_TOKEN = "N33.loopback-token"
        const val N33_EXEMPTION_SET = "N33.exemption-set"
        const val N36_COUNT = "N36.implementer-count"
        const val N36_NAME = "N36.config-name"
        const val N37_PRODUCTION_SOURCE = "N37.production-source"
        const val N37_SOURCE_PARAMETER = "N37.source-parameter"
        const val N37_SOURCE_IMPLEMENTER = "N37.source-implementer"
        const val N38_TRUST_CONSTRUCTION = "N38.trust-construction"
        const val N39_CONFIG_SHAPE = "N39.config-shape"
        const val N39_CONFIG_NAMED_OUTSIDE = "N39.config-named-outside"
        const val N39_SOURCE_NAMED_OUTSIDE = "N39.source-named-outside"
        const val N39_POLICY_NAMED_OUTSIDE = "N39.policy-named-outside"
        const val N35_IMPORT = "N35.import"
        const val N35_NAMED_IN_CODE = "N35.named-in-code"
        const val N34_UNEXPECTED = "N34.unexpected"
        const val N34_MISSING = "N34.missing"
    }

    private enum class Role { PURE, ANDROID }

    /** File name to role (see the class comment on roles). */
    private val manifest: Map<String, Role> = linkedMapOf(
        "GuardReason.kt" to Role.PURE,
        "HostRule.kt" to Role.PURE,
        "AddressPolicy.kt" to Role.PURE,
        "GuardCtx.kt" to Role.PURE,
        "NetworkSnapshot.kt" to Role.PURE,
        "Transport.kt" to Role.PURE,
        "AndroidNetworkSnapshot.kt" to Role.ANDROID,
        "GuardConfig.kt" to Role.PURE,
    )

    private val files: List<String> = manifest.keys.toList()

    private val pureFiles: List<String> = manifest.filterValues { it == Role.PURE }.keys.toList()

    private val androidFiles: List<String> = manifest.filterValues { it == Role.ANDROID }.keys.toList()

    private fun mainRoot(): File {
        val candidates = listOf(File("src/main"), File("app/src/main"))
        return candidates.firstOrNull { File(it, "java/dev/jarvis/assistant/net").isDirectory }
            ?: throw AssertionError("cannot find src/main/java/dev/jarvis/assistant/net from ${File(".").absoluteFile}")
    }

    private fun netDirOf(root: File) = File(root, "java/dev/jarvis/assistant/net")

    private fun netDir() = netDirOf(mainRoot())

    /** The live tests require every manifest file to exist, with the original message. */
    private fun assertManifestFilesExist() {
        for (name in files) {
            val f = File(netDir(), name)
            assertTrue("${f.path} must exist", f.isFile)
        }
    }

    /** Text of a manifest file under [root], or null if it is absent (N34 reports absence). */
    private fun gateText(root: File, name: String): String? {
        val f = File(netDirOf(root), name)
        return if (f.isFile) f.readText() else null
    }

    private fun describe(findings: List<Finding>): String =
        findings.joinToString("\n") { "${it.gate} ${it.rule} ${it.file}: ${it.detail}" }

    private fun stripComments(s: String): String =
        s.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ").replace(Regex("//[^\\n]*"), " ")

    // Class header with a supertype list naming AddressPolicy. The optional (...) swallows a flat
    // constructor parameter list so a parameter of type AddressPolicy does not count. The supertype
    // list may not cross a closing brace, so an earlier declaration cannot reach a later type.
    private val implementer = Regex(
        "\\b(?:object|class)\\s+\\w+(?:\\s*\\([^)]*\\))?\\s*:\\s*[^{=}]*?\\bAddressPolicy\\b|\\bobject\\s*:\\s*[^{=}]*?\\bAddressPolicy\\b",
    )

    // The pattern as it was before the boundary fix. It is kept only as a positive control: it must
    // still match the brace-crossing sample, which shows that the sample exercises the defect.
    private val legacyImplementer = Regex(
        "\\b(?:object|class)\\s+\\w+(?:\\s*\\([^)]*\\))?\\s*:\\s*[^{=]*?\\bAddressPolicy\\b|\\bobject\\s*:\\s*[^{=]*?\\bAddressPolicy\\b",
    )

    // An earlier declaration, a closing brace, then a later class that only takes an AddressPolicy
    // parameter. It implements nothing.
    private val braceCrossingSample =
        "object NoNetwork : Baseline\n}\ninternal class Holder(\n    private val policy: AddressPolicy,\n) {"

    // Same shape as [implementer], for a supertype named GuardConfig or NetworkStateSource. The
    // supertype list may not cross a closing brace, so an earlier declaration cannot reach a later type.
    private fun implementerOf(type: String) = Regex(
        "\\b(?:object|class)\\s+\\w+(?:\\s*\\([^)]*\\))?\\s*:\\s*[^{=}]*?\\b$type\\b|\\bobject\\s*:\\s*[^{=}]*?\\b$type\\b",
    )

    private val configImplementer = implementerOf("GuardConfig")
    private val sourceImplementer = implementerOf("NetworkStateSource")

    private fun mainSources(root: File): List<File> =
        root.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java") }.toList()

    // ---- Gates: functions over a root directory ----

    /** N11: exactly one AddressPolicy implementation under [root], and it is ProductionAddressPolicy. */
    private fun gateN11(root: File, sourceFloor: Int): List<Finding> {
        val out = ArrayList<Finding>()
        val sources = root.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java") }.toList()
        if (!(sources.size > sourceFloor)) {
            out += Finding("N11", RuleId.N11_SOURCE_FLOOR, "(main sources)", "main sources found: ${sources.size}, need more than $sourceFloor")
        }
        val hits = sources.flatMap { f -> implementer.findAll(stripComments(f.readText())).map { f.name to it.value }.toList() }
        if (hits.size != 1) {
            out += Finding("N11", RuleId.N11_COUNT, "(main sources)", "implementations: $hits")
        } else if (!hits[0].second.contains("ProductionAddressPolicy")) {
            out += Finding("N11", RuleId.N11_POLICY_NAME, hits[0].first, hits[0].second)
        }
        return out
    }

    /** N31: no okhttp3, okio or android import in the pure files, and no such package named in code. */
    private fun gateN31(root: File): List<Finding> {
        val out = ArrayList<Finding>()
        for (name in pureFiles) {
            val code = stripComments(gateText(root, name) ?: continue)
            val imports = code.lines().map { it.trim() }.filter { it.startsWith("import ") }
            for (i in imports) {
                if (i.startsWith("import okhttp3") || i.startsWith("import okio") || i.startsWith("import android.")) {
                    out += Finding("N31", RuleId.N31_IMPORT, name, "'$i'")
                }
            }
            if (Regex("\\bokhttp3\\.").containsMatchIn(code)) {
                out += Finding("N31", RuleId.N31_NAMED_IN_CODE, name, "must not name okhttp3 in code")
            }
            if (Regex("\\bandroid\\.\\w").containsMatchIn(code)) {
                out += Finding("N31", RuleId.N31_NAMED_IN_CODE, name, "must not name an android package in code")
            }
        }
        return out
    }

    /** N32: none of the banned wording, searched in the raw lowercased text, comments included. */
    private fun gateN32(root: File): List<Finding> {
        val out = ArrayList<Finding>()
        val banned = listOf("guarantee", "ensures", "a network change is detected")
        for (name in files) {
            val t = (gateText(root, name) ?: continue).lowercase()
            for (b in banned) {
                if (t.contains(b)) out += Finding("N32", RuleId.N32_BANNED_PHRASE, name, "must not contain '$b'")
            }
        }
        return out
    }

    /**
     * N33: no identifier that names a test bypass. A token is classified once, with the bypass
     * names checked before the loopback spelling. The remaining loopback-like tokens must be
     * exactly {LOOPBACK}, the one exempt class name.
     */
    private fun gateN33(root: File): List<Finding> {
        val out = ArrayList<Finding>()
        val token = Regex("[A-Za-z_][A-Za-z0-9_]*")
        val loopbackLike = ArrayList<String>()
        for (name in files) {
            val reported = LinkedHashSet<String>()
            for (t in token.findAll(stripComments(gateText(root, name) ?: continue)).map { it.value }) {
                if (t.contains("allowLoopback") || t.contains("TestGuardConfig")) {
                    if (reported.add(t)) out += Finding("N33", RuleId.N33_BYPASS_NAME, name, "identifier '$t'")
                } else if (t.contains("loopback") || t.contains("Loopback")) {
                    if (reported.add(t)) out += Finding("N33", RuleId.N33_LOOPBACK_TOKEN, name, "identifier '$t' (mixed or lower case)")
                } else if (t.contains("loopback", ignoreCase = true)) {
                    loopbackLike += t
                }
            }
        }
        // The one exemption: the class name for 127.0.0.0/8, the loopback category of the H1 design
        // (section 7). It labels a denied range and allows nothing.
        if (loopbackLike.toSet() != setOf("LOOPBACK")) {
            out += Finding("N33", RuleId.N33_EXEMPTION_SET, "(manifest files)", "expected [LOOPBACK], found ${loopbackLike.toSet()}")
        }
        return out
    }

    /** N36: exactly one GuardConfig implementation under [root], and it is ProductionGuardConfig. */
    private fun gateN36(root: File): List<Finding> {
        val out = ArrayList<Finding>()
        val hits = mainSources(root).flatMap { f -> configImplementer.findAll(stripComments(f.readText())).map { f.name to it.value }.toList() }
        if (hits.size != 1) {
            out += Finding("N36", RuleId.N36_COUNT, "(main sources)", "implementations: $hits")
        } else if (!hits[0].second.contains("ProductionGuardConfig")) {
            out += Finding("N36", RuleId.N36_NAME, hits[0].first, hits[0].second)
        }
        return out
    }

    /**
     * N37: ProductionGuardConfig is built from AndroidNetworkSnapshot and takes no NetworkStateSource
     * parameter (A2 section 3.4 (i)), and AndroidNetworkSnapshot is the only implementer of
     * NetworkStateSource in main. This reads text. It cannot show which source is used at run time.
     */
    private fun gateN37(root: File): List<Finding> {
        val out = ArrayList<Finding>()
        val header = Regex("\\bclass\\s+ProductionGuardConfig\\s*\\(([^)]*)\\)")
        val sources = mainSources(root)
        val found = sources.firstNotNullOfOrNull { f -> header.find(stripComments(f.readText()))?.let { f.name to it.groupValues[1] } }
        if (found == null) {
            out += Finding("N37", RuleId.N37_PRODUCTION_SOURCE, "(main sources)", "ProductionGuardConfig with a constructor was not found")
        } else {
            val params = found.second
            if (!Regex("\\bAndroidNetworkSnapshot\\b").containsMatchIn(params)) {
                out += Finding("N37", RuleId.N37_PRODUCTION_SOURCE, found.first, "constructor must take AndroidNetworkSnapshot: '$params'")
            }
            if (Regex("\\bNetworkStateSource\\b").containsMatchIn(params)) {
                out += Finding("N37", RuleId.N37_SOURCE_PARAMETER, found.first, "constructor must not take NetworkStateSource: '$params'")
            }
        }
        val hits = sources.flatMap { f -> sourceImplementer.findAll(stripComments(f.readText())).map { f.name to it.value }.toList() }
        if (hits.size != 1 || !hits[0].second.contains("AndroidNetworkSnapshot")) {
            out += Finding("N37", RuleId.N37_SOURCE_IMPLEMENTER, "(main sources)", "NetworkStateSource implementations: $hits")
        }
        return out
    }

    /** N38: no file in the manifest names SSLContext, a trust manager or a HostnameVerifier. */
    private fun gateN38(root: File): List<Finding> {
        val out = ArrayList<Finding>()
        val token = Regex("[A-Za-z_][A-Za-z0-9_]*")
        for (name in files) {
            val reported = LinkedHashSet<String>()
            for (t in token.findAll(stripComments(gateText(root, name) ?: continue)).map { it.value }) {
                if (t.contains("SSLContext") || t.contains("TrustManager") || t.contains("HostnameVerifier")) {
                    if (reported.add(t)) out += Finding("N38", RuleId.N38_TRUST_CONSTRUCTION, name, "identifier '$t'")
                }
            }
        }
        return out
    }

    /**
     * The lines of [source] that can hold code. Blank lines and lines that start with "//" are
     * dropped. For a line that starts with "/*" or "*", only the text after the last "*/" is kept, if
     * any. Every other line is kept whole. Nothing is stripped inside a line, so a "//" inside a
     * string literal cannot hide code. A trailing comment stays on its code line.
     */
    private fun codeLines(source: String): List<String> = source.lines().mapNotNull { raw ->
        val t = raw.trim()
        when {
            t.isEmpty() || t.startsWith("//") -> null
            t.startsWith("/*") || t.startsWith("*") -> {
                val i = t.lastIndexOf("*/")
                if (i >= 0) t.substring(i + 2).trim().ifEmpty { null } else null
            }
            else -> t
        }
    }

    /** The code of a file as one normalized line: whitespace collapsed, no trailing comma, no padding inside parentheses. */
    private fun normalizeShape(source: String): String =
        codeLines(source).joinToString(" ").replace(Regex("\\s+"), " ")
            .replace(Regex(",\\s*\\)"), ")").replace(Regex("\\(\\s+"), "(").replace(Regex("\\s+\\)"), ")").trim()

    /** The approved code of net/GuardConfig.kt (A2 section 4: address policy and network-state source). See the class comment for how it changes. */
    private val guardConfigGolden =
        "package dev.jarvis.assistant.net internal interface GuardConfig { " +
            "val addressPolicy: AddressPolicy val networkState: NetworkStateSource } " +
            "internal class ProductionGuardConfig(snapshot: AndroidNetworkSnapshot) : GuardConfig { " +
            "override val addressPolicy: AddressPolicy = ProductionAddressPolicy " +
            "override val networkState: NetworkStateSource = snapshot }"

    private val netPrefix = "java/dev/jarvis/assistant/net/"
    private val n39ConfigAllowed = setOf(netPrefix + "GuardConfig.kt")
    private val n39SourceAllowed = setOf(netPrefix + "NetworkSnapshot.kt", netPrefix + "AndroidNetworkSnapshot.kt", netPrefix + "GuardConfig.kt")
    private val n39PolicyAllowed = setOf(netPrefix + "AddressPolicy.kt", netPrefix + "GuardConfig.kt")

    /** N39: the GuardConfig.kt shape pin and the naming census. A mismatch is a stop-and-review condition. */
    private fun gateN39(root: File): List<Finding> {
        val out = ArrayList<Finding>()
        val config = File(netDirOf(root), "GuardConfig.kt")
        if (config.isFile) {
            val actual = normalizeShape(config.readText())
            if (actual != guardConfigGolden) {
                out += Finding(
                    "N39", RuleId.N39_CONFIG_SHAPE, "GuardConfig.kt",
                    "STOP AND REVIEW. Do not regenerate the golden. See the maintenance rule in the class comment.\n" +
                        "expected: $guardConfigGolden\nactual:   $actual",
                )
            }
        }
        for (f in mainSources(root)) {
            val rel = f.relativeTo(root).path.replace(File.separatorChar, '/')
            val lines = codeLines(f.readText())
            fun names(type: String) = lines.any { Regex("\\b$type\\b").containsMatchIn(it) }
            if (rel !in n39ConfigAllowed && (names("GuardConfig") || names("ProductionGuardConfig"))) {
                out += Finding("N39", RuleId.N39_CONFIG_NAMED_OUTSIDE, f.name, "$rel names GuardConfig or ProductionGuardConfig")
            }
            if (rel !in n39SourceAllowed && names("NetworkStateSource")) {
                out += Finding("N39", RuleId.N39_SOURCE_NAMED_OUTSIDE, f.name, "$rel names NetworkStateSource")
            }
            if (rel !in n39PolicyAllowed && names("AddressPolicy")) {
                out += Finding("N39", RuleId.N39_POLICY_NAMED_OUTSIDE, f.name, "$rel names AddressPolicy")
            }
        }
        return out
    }

    /** N35: the ANDROID-role files import no okhttp3 or okio, and name no okhttp3 package in code. */
    private fun gateN35(root: File): List<Finding> {
        val out = ArrayList<Finding>()
        for (name in androidFiles) {
            val code = stripComments(gateText(root, name) ?: continue)
            for (i in code.lines().map { it.trim() }.filter { it.startsWith("import ") }) {
                if (i.startsWith("import okhttp3") || i.startsWith("import okio")) {
                    out += Finding("N35", RuleId.N35_IMPORT, name, "'$i'")
                }
            }
            if (Regex("\\bokhttp3\\.").containsMatchIn(code)) {
                out += Finding("N35", RuleId.N35_NAMED_IN_CODE, name, "must not name okhttp3 in code")
            }
        }
        return out
    }

    /** N34: the net directory holds exactly the manifest files, no more and no fewer. */
    private fun gateN34(root: File): List<Finding> {
        val out = ArrayList<Finding>()
        val dir = netDirOf(root)
        for (name in files) {
            if (!File(dir, name).isFile) out += Finding("N34", RuleId.N34_MISSING, name, "$name must exist")
        }
        val present = (dir.listFiles() ?: emptyArray()).map { it.name }.sorted()
        for (name in present) {
            if (name !in manifest) out += Finding("N34", RuleId.N34_UNEXPECTED, name, "$name is not in the manifest")
        }
        return out
    }

    /** All gates over [root]. */
    private fun allGates(root: File, sourceFloor: Int): List<Finding> =
        gateN11(root, sourceFloor) + gateN31(root) + gateN32(root) + gateN33(root) + gateN34(root) + gateN35(root) + gateN36(root) + gateN37(root) + gateN38(root) + gateN39(root)

    // ---- Live tests: the gates over the real main source root ----

    @Test
    fun n11_production_code_has_exactly_one_address_policy_implementation() {
        // The detector must see what it is meant to see.
        for (positive in listOf(
            "internal object X : AddressPolicy {",
            "class Y(val a: Int) : Foo, AddressPolicy {",
            "val p = object : AddressPolicy {",
        )) assertTrue("detector must match: $positive", implementer.containsMatchIn(positive))
        for (negative in listOf(
            "class Z(private val policy: AddressPolicy) {",
            "fun f(p: AddressPolicy) {",
            "val q: AddressPolicy = X",
            "internal interface AddressPolicy {",
            braceCrossingSample,
        )) assertFalse("detector must not match: $negative", implementer.containsMatchIn(negative))
        assertTrue("the old pattern must match the brace-crossing sample", legacyImplementer.containsMatchIn(braceCrossingSample))

        val findings = gateN11(mainRoot(), 5)
        assertTrue(describe(findings), findings.isEmpty())
    }

    @Test
    fun n31_the_pure_files_import_no_okhttp_and_no_android_type() {
        assertManifestFilesExist()
        val findings = gateN31(mainRoot())
        assertTrue(describe(findings), findings.isEmpty())
    }

    @Test
    fun n32_the_files_use_none_of_the_banned_wording() {
        assertManifestFilesExist()
        val findings = gateN32(mainRoot())
        assertTrue(describe(findings), findings.isEmpty())
    }

    @Test
    fun n33_the_files_name_no_identifier_that_suggests_a_test_bypass() {
        assertManifestFilesExist()
        val findings = gateN33(mainRoot())
        assertTrue(describe(findings), findings.isEmpty())
    }

    @Test
    fun n35_android_role_file_imports_no_okhttp() {
        assertManifestFilesExist()
        val findings = gateN35(mainRoot())
        assertTrue(describe(findings), findings.isEmpty())
    }

    @Test
    fun n36_exactly_one_guard_config_implementation() {
        // The detector must see what it is meant to see.
        for (positive in listOf(
            "internal class ProductionGuardConfig(snapshot: AndroidNetworkSnapshot) : GuardConfig {",
            "internal object X : GuardConfig {",
            "val p = object : GuardConfig {",
        )) assertTrue("detector must match: $positive", configImplementer.containsMatchIn(positive))
        for (negative in listOf(
            "class Z(private val config: GuardConfig) {",
            "fun f(c: GuardConfig) {",
            "internal interface GuardConfig {",
            "internal class OtherGuardConfigHolder {",
        )) assertFalse("detector must not match: $negative", configImplementer.containsMatchIn(negative))

        val findings = gateN36(mainRoot())
        assertTrue(describe(findings), findings.isEmpty())
    }

    @Test
    fun n37_production_config_uses_android_snapshot() {
        for (positive in listOf(
            "internal class AndroidNetworkSnapshot(private val c: ConnectivityManager) : NetworkStateSource {",
            "val s = object : NetworkStateSource {",
        )) assertTrue("detector must match: $positive", sourceImplementer.containsMatchIn(positive))
        for (negative in listOf(
            "private val source: NetworkStateSource,",
            "internal interface NetworkStateSource {",
            "object NoNetwork : Baseline\n}\ninternal class X(\n    private val s: NetworkStateSource,\n) {",
        )) assertFalse("detector must not match: $negative", sourceImplementer.containsMatchIn(negative))

        assertManifestFilesExist()
        val findings = gateN37(mainRoot())
        assertTrue(describe(findings), findings.isEmpty())
    }

    @Test
    fun n38_no_trust_construction_in_net() {
        assertManifestFilesExist()
        val findings = gateN38(mainRoot())
        assertTrue(describe(findings), findings.isEmpty())
    }

    @Test
    fun n39_guard_config_shape_and_naming_census_on_the_real_tree() {
        // The line filter must keep what it is meant to keep and drop what it is meant to drop.
        assertEquals(
            listOf("val a = 1", "val b = 2 // trailing"),
            codeLines("// own line\n\n/**\n * doc\n */\nval a = 1\n   val b = 2 // trailing\n"),
        )
        assertEquals(listOf("val c = 3"), codeLines("/* x */ val c = 3"))
        assertEquals(listOf("unstarred line"), codeLines("/*\nunstarred line\n*/"))
        // The shape normalization ignores layout, comments and a trailing comma, and nothing else.
        assertEquals(
            normalizeShape("// note\nclass A(\n    x: Int,\n)\n/* other note */\n"),
            normalizeShape("class A(x: Int)"),
        )
        assertFalse(normalizeShape("class A(x: Int)") == normalizeShape("class A(x: Long)"))

        assertManifestFilesExist()
        val findings = gateN39(mainRoot())
        assertTrue(describe(findings), findings.isEmpty())
    }

    @Test
    fun n34_the_net_directory_holds_exactly_the_manifest_files() {
        val findings = gateN34(mainRoot())
        assertTrue(describe(findings), findings.isEmpty())
        // The manifest itself is the exact set of files in net/, written out here on purpose.
        assertEquals(
            setOf(
                "GuardReason.kt", "HostRule.kt", "AddressPolicy.kt", "GuardCtx.kt", "NetworkSnapshot.kt", "Transport.kt",
                "AndroidNetworkSnapshot.kt", "GuardConfig.kt",
            ),
            manifest.keys,
        )
    }

    // ---- Live-tree isolation guard (read-only, runs around every test in this class) ----

    @get:Rule
    val tmp = TemporaryFolder()

    private var liveBaseline: Map<String, String>? = null

    @Before
    fun snapshotLiveNetTree() {
        liveBaseline = snapshotNet(netDir())
    }

    @After
    fun verifyLiveNetTreeUnchanged() {
        val before = liveBaseline ?: throw AssertionError("LIVE-TREE ISOLATION: baseline was not taken")
        val diff = describeSnapshotDiff(before, snapshotNet(netDir()))
        if (diff.isNotEmpty()) throw AssertionError("LIVE-TREE ISOLATION VIOLATION:\n$diff")
    }

    /**
     * Read-only snapshot of a directory tree. Key: path relative to [dir] with '/' separators.
     * Value: "dir" for a directory, or "file|size|mtime|sha256" for a file. Live files are opened for
     * reading only; nothing is created, written, renamed, deleted or touched.
     */
    private fun snapshotNet(dir: File): Map<String, String> {
        val out = sortedMapOf<String, String>()
        for (f in dir.walkTopDown()) {
            if (f == dir) continue
            val rel = f.relativeTo(dir).path.replace(File.separatorChar, '/')
            out[rel] = if (f.isDirectory) "dir" else "file|${f.length()}|${f.lastModified()}|${sha256(f)}"
        }
        return out
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Added, removed and changed relative paths between two snapshots. Empty if they are equal. */
    private fun describeSnapshotDiff(before: Map<String, String>, after: Map<String, String>): String {
        val lines = ArrayList<String>()
        for (k in after.keys - before.keys) lines += "added: $k"
        for (k in before.keys - after.keys) lines += "removed: $k"
        for (k in before.keys.intersect(after.keys)) {
            val x = before[k]!!
            val y = after[k]!!
            if (x != y) lines += "changed: $k (${describeEntryChange(x, y)})"
        }
        return lines.joinToString("\n")
    }

    private fun describeEntryChange(x: String, y: String): String {
        val a = x.split('|')
        val b = y.split('|')
        if (a[0] != b[0]) return "kind ${a[0]} -> ${b[0]}"
        val names = listOf("size", "mtime", "sha256")
        return (1..3).filter { a.getOrNull(it) != b.getOrNull(it) }
            .joinToString(", ") { "${names[it - 1]} ${a.getOrNull(it)} -> ${b.getOrNull(it)}" }
    }

    // ---- Temporary-tree fixtures: each gate must fail on a violating tree and pass on a clean one ----

    // Fixture trees hold few sources, so the source-count floor is a parameter. The full clean tree
    // passes; a tree with one file deleted must also pass so a missing file is reported only by N34.
    private val fixtureFloor = 3

    private val cleanTree: Map<String, String> = linkedMapOf(
        "GuardReason.kt" to "package dev.jarvis.assistant.net\n\ninternal enum class GuardReason { FIRST, SECOND }\n",
        "HostRule.kt" to "package dev.jarvis.assistant.net\n\ninternal object HostRule\n",
        "AddressPolicy.kt" to "package dev.jarvis.assistant.net\n\n" +
            "internal interface AddressPolicy\n\n" +
            "internal enum class AddressClass { LOOPBACK, PUBLIC }\n\n" +
            "internal object ProductionAddressPolicy : AddressPolicy\n",
        "GuardCtx.kt" to "package dev.jarvis.assistant.net\n\nimport java.io.Closeable\n\ninternal class GuardCtx\n",
        "NetworkSnapshot.kt" to "package dev.jarvis.assistant.net\n\ninternal interface NetworkStateSource\n\ninternal class NetworkSnapshot\n",
        "Transport.kt" to "package dev.jarvis.assistant.net\n\ninternal interface Transport\n",
        "AndroidNetworkSnapshot.kt" to "package dev.jarvis.assistant.net\n\ninternal class AndroidNetworkSnapshot : NetworkStateSource\n",
        "GuardConfig.kt" to "package dev.jarvis.assistant.net\n\n" +
            "internal interface GuardConfig {\n" +
            "    val addressPolicy: AddressPolicy\n" +
            "    val networkState: NetworkStateSource\n}\n\n" +
            "internal class ProductionGuardConfig(snapshot: AndroidNetworkSnapshot) : GuardConfig {\n" +
            "    override val addressPolicy: AddressPolicy = ProductionAddressPolicy\n" +
            "    override val networkState: NetworkStateSource = snapshot\n}\n",
    )

    /** A clean tree of the manifest files under a fresh temporary directory. Returns the fixture main root. */
    private fun buildCleanTree(): File {
        val root = tmp.newFolder("fixture")
        val dir = netDirOf(root)
        dir.mkdirs()
        for ((name, text) in cleanTree) File(dir, name).writeText(text)
        return root
    }

    private fun appendToFixture(root: File, name: String, extra: String) {
        File(netDirOf(root), name).appendText(extra)
    }

    private fun assertExactly(findings: List<Finding>, vararg expected: Pair<String, String>) {
        assertEquals(
            describe(findings),
            expected.map { "${it.first}@${it.second}" }.sorted(),
            findings.map { "${it.rule}@${it.file}" }.sorted(),
        )
    }

    @Test
    fun f01_clean_tree_produces_no_findings() {
        val findings = allGates(buildCleanTree(), fixtureFloor)
        assertTrue(describe(findings), findings.isEmpty())
    }

    @Test
    fun f02_n11_second_address_policy_implementer_is_flagged() {
        val root = buildCleanTree()
        val other = File(root, "java/dev/jarvis/assistant/other")
        other.mkdirs()
        File(other, "Second.kt").writeText(
            "package dev.jarvis.assistant.other\n\ninternal object SecondPolicy : dev.jarvis.assistant.net.AddressPolicy\n",
        )
        val findings = allGates(root, fixtureFloor)
        // The census also reports the file that names AddressPolicy outside its allowed files.
        assertExactly(findings, RuleId.N11_COUNT to "(main sources)", RuleId.N39_POLICY_NAMED_OUTSIDE to "Second.kt")
        assertTrue(describe(findings), findings.first { it.rule == RuleId.N11_COUNT }.detail.contains("Second.kt"))
    }

    @Test
    fun f03_n31_okhttp3_import_is_flagged() {
        val root = buildCleanTree()
        appendToFixture(root, "GuardCtx.kt", "\nimport okhttp3.OkHttpClient\n")
        val findings = allGates(root, fixtureFloor)
        // An import line is also code, so the import rule and the named-in-code rule both match it.
        // Two distinct N31 findings is the intended behavior of the current gate rules.
        assertExactly(findings, RuleId.N31_IMPORT to "GuardCtx.kt", RuleId.N31_NAMED_IN_CODE to "GuardCtx.kt")
        assertTrue(describe(findings), findings.all { it.gate == "N31" })
        assertTrue(describe(findings), findings.first { it.rule == RuleId.N31_IMPORT }.detail.contains("import okhttp3.OkHttpClient"))
    }

    @Test
    fun f04_n31_android_reference_in_code_is_flagged() {
        val root = buildCleanTree()
        appendToFixture(root, "GuardCtx.kt", "\nfun x() = android.os.Build.VERSION.SDK_INT\n")
        val findings = allGates(root, fixtureFloor)
        assertExactly(findings, RuleId.N31_NAMED_IN_CODE to "GuardCtx.kt")
        assertFalse(describe(findings), findings.any { it.rule == RuleId.N31_IMPORT })
        assertTrue(describe(findings), findings[0].detail.contains("android"))
    }

    @Test
    fun f13_n31_okhttp3_import_in_transport_is_flagged() {
        val root = buildCleanTree()
        appendToFixture(root, "Transport.kt", "\nimport okhttp3.OkHttpClient\n")
        val findings = allGates(root, fixtureFloor)
        // Same two distinct N31 rules as f03, here for the transport file.
        assertExactly(findings, RuleId.N31_IMPORT to "Transport.kt", RuleId.N31_NAMED_IN_CODE to "Transport.kt")
        assertTrue(describe(findings), findings.all { it.gate == "N31" })
        assertTrue(describe(findings), findings.first { it.rule == RuleId.N31_IMPORT }.detail.contains("import okhttp3.OkHttpClient"))
    }

    @Test
    fun f14_n31_android_import_in_a_pure_file_is_flagged() {
        val root = buildCleanTree()
        appendToFixture(root, "GuardCtx.kt", "\nimport android.net.Network\n")
        val findings = allGates(root, fixtureFloor)
        // A PURE file importing an android type: the import rule and the named-in-code rule both match.
        assertExactly(findings, RuleId.N31_IMPORT to "GuardCtx.kt", RuleId.N31_NAMED_IN_CODE to "GuardCtx.kt")
        assertTrue(describe(findings), findings.all { it.gate == "N31" })
        assertTrue(describe(findings), findings.first { it.rule == RuleId.N31_IMPORT }.detail.contains("import android.net.Network"))
    }

    @Test
    fun f15_n35_okhttp3_import_in_the_android_role_file_is_flagged() {
        val root = buildCleanTree()
        appendToFixture(root, "AndroidNetworkSnapshot.kt", "\nimport okhttp3.OkHttpClient\n")
        val findings = allGates(root, fixtureFloor)
        // Two distinct N35 findings, for the import and for the name in code. N31 does not scan this file.
        assertExactly(findings, RuleId.N35_IMPORT to "AndroidNetworkSnapshot.kt", RuleId.N35_NAMED_IN_CODE to "AndroidNetworkSnapshot.kt")
        assertTrue(describe(findings), findings.all { it.gate == "N35" })
        assertTrue(describe(findings), findings.first { it.rule == RuleId.N35_IMPORT }.detail.contains("import okhttp3.OkHttpClient"))
    }

    @Test
    fun f16_n36_second_guard_config_implementer_is_flagged() {
        val root = buildCleanTree()
        val other = File(root, "java/dev/jarvis/assistant/other")
        other.mkdirs()
        File(other, "SecondConfig.kt").writeText(
            "package dev.jarvis.assistant.other\n\ninternal object SecondConfig : dev.jarvis.assistant.net.GuardConfig\n",
        )
        val findings = allGates(root, fixtureFloor)
        // The census also reports the file that names GuardConfig outside net/GuardConfig.kt.
        assertExactly(findings, RuleId.N36_COUNT to "(main sources)", RuleId.N39_CONFIG_NAMED_OUTSIDE to "SecondConfig.kt")
        assertTrue(describe(findings), findings.first { it.rule == RuleId.N36_COUNT }.detail.contains("SecondConfig.kt"))
    }

    @Test
    fun f17_n37_production_config_source_rules_are_flagged() {
        val root = buildCleanTree()
        // The production config takes the interface instead of the concrete type, and a second
        // implementer of the source interface exists elsewhere in main.
        val config = File(netDirOf(root), "GuardConfig.kt")
        config.writeText(config.readText().replace("snapshot: AndroidNetworkSnapshot", "snapshot: NetworkStateSource"))
        val other = File(root, "java/dev/jarvis/assistant/other")
        other.mkdirs()
        File(other, "FakeSource.kt").writeText(
            "package dev.jarvis.assistant.other\n\ninternal object FakeSource : dev.jarvis.assistant.net.NetworkStateSource\n",
        )
        val findings = allGates(root, fixtureFloor)
        // Three distinct N37 rules, each asserted by its identifier. N39 reports the same two edits
        // from its own side: the changed shape of GuardConfig.kt and the extra source implementer.
        assertExactly(
            findings,
            RuleId.N37_PRODUCTION_SOURCE to "GuardConfig.kt",
            RuleId.N37_SOURCE_PARAMETER to "GuardConfig.kt",
            RuleId.N37_SOURCE_IMPLEMENTER to "(main sources)",
            RuleId.N39_CONFIG_SHAPE to "GuardConfig.kt",
            RuleId.N39_SOURCE_NAMED_OUTSIDE to "FakeSource.kt",
        )
        assertTrue(describe(findings), findings.all { it.gate == "N37" || it.gate == "N39" })
        assertEquals(3, findings.count { it.gate == "N37" })
        assertTrue(describe(findings), findings.first { it.rule == RuleId.N37_PRODUCTION_SOURCE }.detail.contains("must take AndroidNetworkSnapshot"))
        assertTrue(describe(findings), findings.first { it.rule == RuleId.N37_SOURCE_PARAMETER }.detail.contains("must not take NetworkStateSource"))
        assertTrue(describe(findings), findings.first { it.rule == RuleId.N37_SOURCE_IMPLEMENTER }.detail.contains("FakeSource.kt"))
    }

    @Test
    fun f18_n38_trust_construction_in_net_is_flagged() {
        val root = buildCleanTree()
        appendToFixture(root, "GuardCtx.kt", "\nval c = javax.net.ssl.SSLContext.getInstance(\"TLS\")\n")
        val findings = allGates(root, fixtureFloor)
        assertExactly(findings, RuleId.N38_TRUST_CONSTRUCTION to "GuardCtx.kt")
        assertTrue(describe(findings), findings[0].detail.contains("SSLContext"))
    }

    @Test
    fun f19_n11_a_closing_brace_stops_the_supertype_search() {
        val root = buildCleanTree()
        val other = File(root, "java/dev/jarvis/assistant/other")
        other.mkdirs()
        val text = "package dev.jarvis.assistant.other\n\n$braceCrossingSample\n}\n"
        val file = File(other, "Holder.kt")
        file.writeText(text)
        assertTrue("the fixture file must be written", file.isFile)
        assertTrue("the fixture file must hold the sample", file.readText().contains(braceCrossingSample))
        assertTrue("the old pattern must match the fixture text", legacyImplementer.containsMatchIn(stripComments(file.readText())))
        assertFalse("the new pattern must not match the fixture text", implementer.containsMatchIn(stripComments(file.readText())))
        // The gate on its own: the one real implementer is counted and the fixture adds none.
        val findings = gateN11(root, fixtureFloor)
        assertTrue(describe(findings), findings.isEmpty())
    }

    // ---- N39 fixtures (f20-f34) ----

    private val otherPackage = "package dev.jarvis.assistant.other\n\n"
    private val netType = "dev.jarvis.assistant.net."

    private fun treeText(root: File): Map<String, String> =
        root.walkTopDown().filter { it.isFile }.associate { it.relativeTo(root).path.replace(File.separatorChar, '/') to it.readText() }

    /** Adds a file under other/ and checks that it was written and that the tree changed. */
    private fun addOther(root: File, name: String, text: String) {
        val before = treeText(root)
        val dir = File(root, "java/dev/jarvis/assistant/other")
        dir.mkdirs()
        val file = File(dir, name)
        assertFalse("$name must not exist before the fixture adds it", file.exists())
        file.writeText(text)
        assertTrue("$name must be written", file.isFile)
        assertTrue("the fixture must change the tree", treeText(root) != before)
    }

    /** Replaces text in net/GuardConfig.kt and checks that the replaced text was there and that the source changed. */
    private fun editConfig(root: File, from: String, to: String) {
        val file = File(netDirOf(root), "GuardConfig.kt")
        val before = file.readText()
        assertTrue("the text to replace must be present: $from", before.contains(from))
        file.writeText(before.replace(from, to))
        assertTrue("the fixture must change the source", file.readText() != before)
    }

    /** What the gates that existed before N39 report. Used to show that a fixture exposed a gap. */
    private fun earlierGates(root: File): List<Finding> = gateN11(root, fixtureFloor) + gateN36(root) + gateN37(root)

    private fun assertEarlierGatesSilent(root: File) {
        val earlier = earlierGates(root)
        assertTrue("the earlier gates must report nothing here: ${describe(earlier)}", earlier.isEmpty())
    }

    @Test
    fun f20_n39_secondary_constructor_on_the_production_config_is_flagged() {
        val root = buildCleanTree()
        editConfig(
            root, "    override val networkState",
            "    constructor(s: NetworkStateSource) : this(s as AndroidNetworkSnapshot)\n    override val networkState",
        )
        assertEarlierGatesSilent(root)
        assertExactly(allGates(root, fixtureFloor), RuleId.N39_CONFIG_SHAPE to "GuardConfig.kt")
    }

    @Test
    fun f21_n39_default_valued_constructor_parameter_is_flagged() {
        val root = buildCleanTree()
        editConfig(root, "snapshot: AndroidNetworkSnapshot)", "snapshot: AndroidNetworkSnapshot = AndroidNetworkSnapshot(cm))")
        // The nested parenthesis also hides the implementer from the older count, which reports it.
        assertExactly(
            allGates(root, fixtureFloor),
            RuleId.N36_COUNT to "(main sources)",
            RuleId.N39_CONFIG_SHAPE to "GuardConfig.kt",
        )
    }

    @Test
    fun f22_n39_generic_guard_config_implementer_is_flagged() {
        val root = buildCleanTree()
        addOther(root, "Second.kt", otherPackage + "internal class Second<T> : ${netType}GuardConfig\n")
        assertEarlierGatesSilent(root)
        assertExactly(allGates(root, fixtureFloor), RuleId.N39_CONFIG_NAMED_OUTSIDE to "Second.kt")
    }

    @Test
    fun f23_n39_guard_config_implementer_with_a_nested_default_is_flagged() {
        val root = buildCleanTree()
        addOther(root, "Second.kt", otherPackage + "internal class Second(val a: Foo = Foo()) : ${netType}GuardConfig\n")
        assertEarlierGatesSilent(root)
        assertExactly(allGates(root, fixtureFloor), RuleId.N39_CONFIG_NAMED_OUTSIDE to "Second.kt")
    }

    @Test
    fun f24_n39_generic_network_state_source_implementer_is_flagged() {
        val root = buildCleanTree()
        addOther(root, "Fake.kt", otherPackage + "internal class Fake<T> : ${netType}NetworkStateSource\n")
        assertEarlierGatesSilent(root)
        assertExactly(allGates(root, fixtureFloor), RuleId.N39_SOURCE_NAMED_OUTSIDE to "Fake.kt")
    }

    @Test
    fun f25_n39_generic_address_policy_implementer_is_flagged() {
        val root = buildCleanTree()
        addOther(root, "Lenient.kt", otherPackage + "internal class Lenient<T> : ${netType}AddressPolicy\n")
        assertEarlierGatesSilent(root)
        assertExactly(allGates(root, fixtureFloor), RuleId.N39_POLICY_NAMED_OUTSIDE to "Lenient.kt")
    }

    @Test
    fun f26_n39_a_string_before_a_declaration_on_one_line_does_not_hide_it() {
        val root = buildCleanTree()
        addOther(root, "Evasion.kt", otherPackage + "val u = \"https://x\"; internal object Evil : ${netType}GuardConfig\n")
        assertEarlierGatesSilent(root)
        assertExactly(allGates(root, fixtureFloor), RuleId.N39_CONFIG_NAMED_OUTSIDE to "Evasion.kt")
    }

    @Test
    fun f27_n39_code_after_a_block_comment_on_one_line_is_flagged() {
        val root = buildCleanTree()
        addOther(root, "Evasion2.kt", otherPackage + "/* note */ internal object Evil2 : ${netType}GuardConfig\n")
        // The older gate sees this one, so it reports it too.
        assertExactly(
            allGates(root, fixtureFloor),
            RuleId.N36_COUNT to "(main sources)",
            RuleId.N39_CONFIG_NAMED_OUTSIDE to "Evasion2.kt",
        )
    }

    @Test
    fun f28_n39_a_typealias_of_guard_config_is_flagged() {
        val root = buildCleanTree()
        addOther(root, "Alias.kt", otherPackage + "typealias Alias = ${netType}GuardConfig\n")
        assertEarlierGatesSilent(root)
        assertExactly(allGates(root, fixtureFloor), RuleId.N39_CONFIG_NAMED_OUTSIDE to "Alias.kt")
    }

    @Test
    fun f29_n39_a_file_named_guard_config_in_another_directory_is_flagged() {
        val root = buildCleanTree()
        addOther(root, "GuardConfig.kt", otherPackage + "internal object Imposter : ${netType}GuardConfig\n")
        // The file name alone does not earn the allowance: only the exact path net/GuardConfig.kt does.
        assertExactly(
            allGates(root, fixtureFloor),
            RuleId.N36_COUNT to "(main sources)",
            RuleId.N39_CONFIG_NAMED_OUTSIDE to "GuardConfig.kt",
        )
    }

    @Test
    fun f30_n39_own_line_comments_kdoc_and_lookalike_names_are_not_flagged() {
        val root = buildCleanTree()
        addOther(
            root, "Notes.kt",
            otherPackage +
                "// GuardConfig and AddressPolicy are only mentioned here\n" +
                "/**\n * Notes on NetworkStateSource, AddressPolicy and ProductionGuardConfig.\n */\n" +
                "val GuardConfigs = 1\nval NotAddressPolicy = 2\nval MyNetworkStateSourceHelper = 3\n",
        )
        val findings = allGates(root, fixtureFloor)
        assertTrue(describe(findings), findings.isEmpty())
    }

    @Test
    fun f31_n39_a_string_literal_naming_a_protected_type_is_flagged_by_design() {
        val root = buildCleanTree()
        addOther(root, "Label.kt", otherPackage + "val label = \"GuardConfig\"\n")
        assertExactly(allGates(root, fixtureFloor), RuleId.N39_CONFIG_NAMED_OUTSIDE to "Label.kt")
    }

    @Test
    fun f32_n39_a_reformatted_config_with_comments_still_matches_the_pin() {
        val root = buildCleanTree()
        val file = File(netDirOf(root), "GuardConfig.kt")
        val before = file.readText()
        file.writeText("// leading note\n" + before.replace("snapshot: AndroidNetworkSnapshot", "\n        snapshot: AndroidNetworkSnapshot,\n    "))
        assertTrue("the fixture must change the source", file.readText() != before)
        val findings = allGates(root, fixtureFloor)
        assertTrue(describe(findings), findings.isEmpty())
    }

    @Test
    fun f33_n39_a_trailing_comment_naming_a_protected_type_is_flagged_by_design() {
        val root = buildCleanTree()
        addOther(root, "Trailing.kt", otherPackage + "val handle = 1 // see GuardConfig for the details\n")
        assertExactly(allGates(root, fixtureFloor), RuleId.N39_CONFIG_NAMED_OUTSIDE to "Trailing.kt")
    }

    @Test
    fun f34_n39_an_unstarred_block_comment_line_naming_a_protected_type_is_flagged_by_design() {
        val root = buildCleanTree()
        addOther(root, "Block.kt", otherPackage + "/*\nGuardConfig is described here on a line without a leading star\n*/\nval x = 1\n")
        assertExactly(allGates(root, fixtureFloor), RuleId.N39_CONFIG_NAMED_OUTSIDE to "Block.kt")
    }

    @Test
    fun f05_n32_banned_wording_in_a_comment_is_flagged() {
        val root = buildCleanTree()
        appendToFixture(root, "HostRule.kt", "// this check ensures nothing\n")
        val findings = allGates(root, fixtureFloor)
        assertExactly(findings, RuleId.N32_BANNED_PHRASE to "HostRule.kt")
        assertTrue(describe(findings), findings[0].detail.contains("ensures"))
    }

    @Test
    fun f06_n33_allowLoopback_identifier_is_flagged() {
        val root = buildCleanTree()
        appendToFixture(root, "GuardCtx.kt", "\nval allowLoopback = false\n")
        val findings = allGates(root, fixtureFloor)
        assertExactly(findings, RuleId.N33_BYPASS_NAME to "GuardCtx.kt")
        assertTrue(describe(findings), findings[0].detail.contains("allowLoopback"))
    }

    @Test
    fun f07_n33_mixed_case_loopback_identifier_is_flagged() {
        val root = buildCleanTree()
        appendToFixture(root, "NetworkSnapshot.kt", "\nval loopbackMode = false\n")
        val findings = allGates(root, fixtureFloor)
        assertExactly(findings, RuleId.N33_LOOPBACK_TOKEN to "NetworkSnapshot.kt")
        assertTrue(describe(findings), findings[0].detail.contains("loopbackMode"))
    }

    @Test
    fun f08_n33_missing_loopback_exemption_token_is_flagged() {
        val root = buildCleanTree()
        val f = File(netDirOf(root), "AddressPolicy.kt")
        f.writeText(f.readText().replace("{ LOOPBACK, PUBLIC }", "{ PUBLIC }"))
        val findings = allGates(root, fixtureFloor)
        assertExactly(findings, RuleId.N33_EXEMPTION_SET to "(manifest files)")
        assertTrue(describe(findings), findings[0].detail.contains("LOOPBACK"))
    }

    @Test
    fun f09_n34_unexpected_file_is_flagged() {
        val root = buildCleanTree()
        File(netDirOf(root), "Extra.kt").writeText("package dev.jarvis.assistant.net\n\ninternal object Extra\n")
        val findings = allGates(root, fixtureFloor)
        assertExactly(findings, RuleId.N34_UNEXPECTED to "Extra.kt")
    }

    @Test
    fun f10_n34_missing_manifest_file_is_flagged() {
        val root = buildCleanTree()
        assertTrue(File(netDirOf(root), "NetworkSnapshot.kt").delete())
        val findings = allGates(root, fixtureFloor)
        assertExactly(findings, RuleId.N34_MISSING to "NetworkSnapshot.kt")
    }

    @Test
    fun f11_n34_unexpected_subdirectory_is_flagged() {
        val root = buildCleanTree()
        assertTrue(File(netDirOf(root), "extra").mkdirs())
        val findings = allGates(root, fixtureFloor)
        assertExactly(findings, RuleId.N34_UNEXPECTED to "extra")
    }

    @Test
    fun f12_fixtures_are_isolated_from_the_live_tree() {
        // Exact before/after comparison of the live net/ tree: recursive entries, sizes, mtimes and
        // SHA-256 of every file. The live tree is only read.
        val before = snapshotNet(netDir())
        assertTrue("live snapshot must contain files", before.values.any { it.startsWith("file|") })

        val root = buildCleanTree()
        appendToFixture(root, "GuardCtx.kt", "\nval allowLoopback = false\n")
        val findings = allGates(root, fixtureFloor)
        assertExactly(findings, RuleId.N33_BYPASS_NAME to "GuardCtx.kt")

        val live = mainRoot().canonicalFile
        val fixture = root.canonicalFile
        assertFalse(
            "fixture root ${fixture.path} must not be inside the live main root ${live.path}",
            fixture == live || fixture.path.startsWith(live.path + File.separator),
        )
        assertTrue(
            "fixture AddressPolicy.kt must differ from the live file",
            File(netDirOf(root), "AddressPolicy.kt").readText() != File(netDir(), "AddressPolicy.kt").readText(),
        )

        val after = snapshotNet(netDir())
        val diff = describeSnapshotDiff(before, after)
        assertTrue("live net/ tree changed:\n$diff", diff.isEmpty())
        assertEquals(before, after)
    }
}
