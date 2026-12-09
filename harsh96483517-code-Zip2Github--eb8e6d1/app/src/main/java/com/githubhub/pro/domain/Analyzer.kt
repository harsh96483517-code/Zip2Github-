package com.githubhub.pro.domain

enum class Severity { CRITICAL, HIGH, MEDIUM, LOW, WARNING, INFO }
enum class Certainty { IDENTIFIED, SUSPECTED }

/** label, default severity, root-cause text, recommended fix, fundamental (can cascade into compile errors), wrapper (summary line, never a root cause). */
enum class Category(
    val label: String, val sev: Severity, val cause: String, val fix: String,
    val fundamental: Boolean = false, val wrapper: Boolean = false,
) {
    GRADLE("Gradle Build Error", Severity.HIGH, "Gradle reported a failure while configuring or running the build.", "Read the 'What went wrong' section of the log and fix the first reported problem."),
    GRADLE_SUMMARY("Gradle Failure Summary", Severity.INFO, "Gradle summary line; it only reports that an earlier error stopped the build.", "Fix the earliest error listed above this line.", wrapper = true),
    PROCESS_EXIT("Step Exit Code", Severity.INFO, "The workflow step exited with a non-zero code because of an earlier failure.", "Fix the earliest error in this step.", wrapper = true),
    KOTLIN_COMPILE("Kotlin Compilation Error", Severity.HIGH, "The Kotlin compiler rejected this source code.", "Open the file at the reported line and correct the syntax or declaration."),
    JAVA_COMPILE("Java Compilation Error", Severity.HIGH, "The Java compiler rejected this source code.", "Open the file at the reported line and correct the syntax or declaration."),
    RESOURCE_LINKING("Android Resource Linking Error", Severity.HIGH, "AAPT2 could not link resources (an attribute, style or reference is invalid).", "Check the XML file and attribute named in the error, and the library that defines it.", fundamental = true),
    XML_PARSE("XML Parsing Error", Severity.HIGH, "An XML file is not well-formed.", "Fix tag nesting, unclosed tags or illegal characters at the reported line.", fundamental = true),
    MANIFEST("Manifest Error", Severity.HIGH, "AndroidManifest.xml is invalid or manifest merging failed.", "Fix the manifest entry named in the error (for example add android:exported or tools:replace).", fundamental = true),
    MISSING_DEPENDENCY("Missing Dependency", Severity.HIGH, "Gradle could not find the requested artifact in any configured repository.", "Check group:artifact:version spelling, the version exists, and the repository that hosts it is declared.", fundamental = true),
    VERSION_CONFLICT("Dependency Version Conflict", Severity.HIGH, "Two dependencies require incompatible versions of the same library.", "Align versions (BOM, constraints or force) so only one version is requested.", fundamental = true),
    REPOSITORY_RESOLUTION("Repository Resolution Failure", Severity.HIGH, "Gradle could not resolve a dependency from the declared repositories.", "Verify repositories {} blocks include google() and mavenCentral() and the coordinates are valid.", fundamental = true),
    SDK_VERSION("SDK Version Error", Severity.HIGH, "The required Android SDK platform or compileSdk is missing or too low.", "Raise compileSdk to the version the error asks for, or downgrade the dependency.", fundamental = true),
    BUILD_TOOLS("Build Tools Error", Severity.HIGH, "The requested Android Build Tools revision is not available.", "Remove buildToolsVersion or use a version available on the runner.", fundamental = true),
    NDK("NDK Error", Severity.HIGH, "The NDK is missing or a wrong version was requested.", "Set android.ndkVersion to an installed NDK or install it in the workflow.", fundamental = true),
    CMAKE("CMake Error", Severity.HIGH, "Native build configuration (CMake/Ninja) failed.", "Check CMakeLists.txt at the reported line and the CMake version.", fundamental = true),
    R8("R8 Error", Severity.HIGH, "R8 shrinking/obfuscation failed, usually from missing classes.", "Add -keep or -dontwarn rules for the classes listed in missing_rules.txt."),
    PROGUARD("ProGuard Error", Severity.HIGH, "A ProGuard rule or referenced class is invalid.", "Fix proguard-rules.pro syntax or add -dontwarn for the reported classes."),
    DEX("DEX Error", Severity.HIGH, "D8/dexing failed (often desugaring, API level or method-count issues).", "Enable coreLibraryDesugaring or multidex, or raise minSdk."),
    DUPLICATE_CLASS("Duplicate Class", Severity.HIGH, "The same class is provided by two different libraries.", "Exclude one of the modules or remove the redundant dependency.", fundamental = true),
    MISSING_IMPORT("Missing Import / Package", Severity.HIGH, "A referenced package or class is not imported or not on the classpath.", "Add the import, or add the dependency that provides the package."),
    UNRESOLVED_REFERENCE("Unresolved Reference", Severity.HIGH, "The referenced function, property or class cannot be resolved in this scope.", "Check the declaration, import and dependency that should provide this symbol."),
    TYPE_MISMATCH("Type Mismatch", Severity.HIGH, "A value of one type is used where a different type is required.", "Convert the value or change the declared type."),
    MISSING_METHOD("Missing Method or Parameter", Severity.HIGH, "No function matches the call (wrong name, parameters or library version).", "Compare the call with the declaration or the library's current API.", ),
    KOTLIN_VERSION("Incompatible Kotlin Version", Severity.HIGH, "A library was compiled with a different Kotlin version than the project uses.", "Align the Kotlin Gradle plugin with the version the libraries need.", fundamental = true),
    GRADLE_VERSION("Incompatible Gradle Version", Severity.HIGH, "The Gradle version does not satisfy a plugin's requirement.", "Update gradle-wrapper.properties distributionUrl to the required version.", fundamental = true),
    AGP("Android Gradle Plugin Compatibility", Severity.HIGH, "The Android Gradle Plugin does not match Gradle, Kotlin or compileSdk.", "Use an AGP version compatible with your Gradle/Kotlin versions.", fundamental = true),
    COMPOSE_COMPILER("Compose Compiler Error", Severity.HIGH, "The Compose compiler failed or does not match the Kotlin version.", "Use the compose compiler extension version that matches your Kotlin version."),
    COMPOSE_DEPENDENCY("Compose Dependency Error", Severity.HIGH, "A Compose library could not be resolved or conflicts with another.", "Use the Compose BOM and remove explicit conflicting versions.", fundamental = true),
    RESOURCE_NOT_FOUND("Resource Not Found", Severity.HIGH, "A resource is referenced but not defined (or is in the wrong folder).", "Create the resource or correct the reference name.", fundamental = true),
    MISSING_FILE("Missing File", Severity.HIGH, "A file required by the build does not exist at the given path.", "Add the file or fix the path in the build script.", fundamental = true),
    INVALID_CONFIG("Invalid Build Configuration", Severity.HIGH, "A Gradle script or configuration is invalid.", "Fix the script at the reported file and line.", fundamental = true),
    JAVA_VERSION("Java Version Mismatch", Severity.HIGH, "The JDK used by the runner does not match what the project/plugins need.", "Set java-version in the workflow (setup-java) to the required version, e.g. 17.", fundamental = true),
    OOM("Out of Memory", Severity.CRITICAL, "The Gradle/Kotlin daemon ran out of heap.", "Increase org.gradle.jvmargs (e.g. -Xmx4g) in gradle.properties."),
    TIMEOUT("Build Timeout", Severity.HIGH, "The job exceeded its time limit or was cancelled for taking too long.", "Enable Gradle caching, reduce tasks, or raise timeout-minutes."),
    NETWORK("Network Dependency Failure", Severity.MEDIUM, "A download failed because of a network or server problem.", "Re-run the build; if it repeats, check the repository's availability."),
    WORKFLOW_YAML("Workflow YAML Error", Severity.CRITICAL, "The GitHub Actions workflow file is invalid.", "Fix the YAML syntax or unknown key at the reported line.", fundamental = true),
    SIGNING("Signing Configuration Error", Severity.HIGH, "The keystore, alias or password is wrong or missing.", "Check the GitHub Secrets used for signing and that the keystore is decoded to the expected path."),
    APK_PACKAGING("APK Packaging Error", Severity.HIGH, "Packaging the APK failed (merge conflicts or duplicate files).", "Add packaging { resources.excludes } for the duplicated paths."),
    AAB("AAB Generation Error", Severity.HIGH, "Creating the Android App Bundle failed.", "Check the bundle task output and signing/config for the release variant."),
    UNIT_TEST("Unit Test Failure", Severity.MEDIUM, "One or more unit tests failed.", "Open the test report and fix the failing assertion, or skip tests in the build workflow."),
    INSTRUMENTATION_TEST("Instrumentation Test Failure", Severity.MEDIUM, "An instrumentation test failed or could not run.", "Instrumented tests need an emulator/device; run them in a job that provides one."),
    ARTIFACT_UPLOAD("Artifact Upload Failure", Severity.MEDIUM, "The artifact upload step found no files or failed.", "Check the artifact path matches where the APK/AAB is actually generated."),
    WARNING_GENERIC("Warning", Severity.WARNING, "Compiler or tool warning; it does not by itself fail the build.", "Review when convenient."),
}

data class Diagnostic(
    val category: Category, val severity: Severity, val message: String,
    val file: String?, val line: Int?, val col: Int?,
    val job: String, val step: String?, val logLine: Int,
    val context: List<String>, val certainty: Certainty,
    val cascading: Boolean = false, val count: Int = 1, val symbol: String? = null,
) {
    val isWarning get() = severity == Severity.WARNING || severity == Severity.INFO
    val blocksBuild get() = !isWarning && !category.wrapper
    val key get() = "${category.name}|${file ?: ""}:${line ?: 0}|${message.take(120)}"
}

data class Analysis(
    val diagnostics: List<Diagnostic>, val errorCount: Int, val warningCount: Int,
    val root: Diagnostic?, val failedTasks: List<String>,
)

object LogAnalyzer {
    private val ts = Regex("^\\d{4}-\\d\\d-\\d\\dT[\\d:.]+Z ?")
    private val ansi = Regex("\u001B\\[[0-9;]*[A-Za-z]")
    private val ws = Regex("^.*?/work/[^/]+/[^/]+/")
    private val ktNew = Regex("^([ew]): (?:file://)?(.+?\\.(?:kts?|java)):(\\d+):(\\d+)\\s*:?\\s*(.*)$")
    private val ktOld = Regex("^([ew]): (.+?\\.kts?): \\((\\d+), (\\d+)\\): (.*)$")
    private val javac = Regex("^(.+\\.java):(\\d+): (error|warning): (.*)$")
    private val xml = Regex("^(\\S+\\.xml):(\\d+)(?::(\\d+))?: (?:AAPT: )?error: (.*)$")
    private val gradleFile = Regex("^(?:Build file|Script) '(.+)' line: (\\d+)")
    private val failedTask = Regex("^> Task (\\S+) FAILED|Execution failed for task '([^']+)'")
    private val warnLine = Regex("^(?:warning: |w: |##\\[warning\\]|.*Deprecated Gradle features were used)")

    private class R(val re: Regex, val cat: Category, val cert: Certainty = Certainty.IDENTIFIED)
    private fun r(p: String, c: Category, cert: Certainty = Certainty.IDENTIFIED) = R(Regex(p, RegexOption.IGNORE_CASE), c, cert)

    private val rules = listOf(
        r("android\\.useAndroidX|AndroidX dependencies", Category.INVALID_CONFIG),
        r("Invalid workflow file|workflow is not valid|Unrecognized named-value|Unexpected value '", Category.WORKFLOW_YAML),
        r("java\\.lang\\.OutOfMemoryError|GC overhead limit|Java heap space|Metaspace|Gradle build daemon disappeared", Category.OOM),
        r("exceeded the maximum execution time|has timed out|The operation was canceled", Category.TIMEOUT),
        r("Could not (GET|HEAD|POST|resolve).*(timed out|Connection (reset|refused)|UnknownHost|Read timed out|Received status code 5)|SocketTimeoutException|UnknownHostException", Category.NETWORK),
        r("Could not find androidx\\.compose|androidx\\.compose.*(requires|incompatible)", Category.COMPOSE_DEPENDENCY),
        r("This version.*of the Compose Compiler requires Kotlin|compose compiler.*(requires|incompatible)", Category.COMPOSE_COMPILER),
        r("@Composable invocations can only happen", Category.COMPOSE_COMPILER),
        r("Duplicate class (\\S+) found in modules", Category.DUPLICATE_CLASS),
        r("Android Gradle plugin requires Java \\d+|Unsupported class file major version|compiled by a more recent version of the Java Runtime|Inconsistent JVM-target compatibility|invalid (source|target) release|Unsupported Java|class file version", Category.JAVA_VERSION),
        r("Minimum supported Gradle version is|requires Gradle|Gradle version .* is required|The Gradle version .* not supported", Category.GRADLE_VERSION),
        r("Android Gradle plugin supports only|requires Android Gradle Plugin|incompatible version \\(AGP|Android Gradle plugin version .* is (too|not)", Category.AGP),
        r("Module was compiled with an incompatible version of Kotlin|binary version of its metadata", Category.KOTLIN_VERSION),
        r("SDK location not found|Failed to find target with hash string|Failed to install the following Android SDK|compile against version \\d+|compileSdkVersion is not specified|Failed to find Platform SDK", Category.SDK_VERSION),
        r("Failed to find Build Tools revision", Category.BUILD_TOOLS),
        r("CMake Error|ninja: error|\\[CXX1405\\]|CMake .* not found", Category.CMAKE),
        r("NDK .*(not found|did not have)|No version of NDK matched|\\[CXX1\\d+\\]", Category.NDK),
        r("Missing classes detected while running R8|ERROR: R8|R8: ", Category.R8),
        r("Warning: there were \\d+ unresolved references|ProGuard", Category.PROGUARD),
        r("Error while dexing|DexArchiveBuilderException|Cannot fit requested classes in a single dex|D8: ", Category.DEX),
        r("Manifest merger failed|AndroidManifest\\.xml.*error|Missing 'package' key|android:exported", Category.MANIFEST),
        r("error: resource (\\S+) .*not found", Category.RESOURCE_NOT_FOUND),
        r("AAPT2? .*(error|failed)|Android resource linking failed|AAPT: error", Category.RESOURCE_LINKING),
        r("XmlPullParserException|SAXParseException|Error parsing XML|The element type .* must be terminated|The markup in the document", Category.XML_PARSE),
        r("Keystore was tampered|keystore password was incorrect|Failed to read key|No key with alias|Keystore file .* not found|SigningConfig .* missing", Category.SIGNING),
        r("More than one file was found with OS independent path|\\d+ files found with path|Execution failed for task ':[^']*:(package|mergeJavaRes|mergeNativeLibs|merge\\w*Assets)", Category.APK_PACKAGING),
        r("Execution failed for task ':[^']*:(bundle|packageBundle)\\w*'", Category.AAB),
        r("Execution failed for task ':[^']*:connected\\w*AndroidTest|INSTRUMENTATION_FAILED", Category.INSTRUMENTATION_TEST),
        r("^> Task \\S*:test\\w*(UnitTest)? FAILED|There were failing tests|\\d+ tests completed, \\d+ failed", Category.UNIT_TEST),
        r("No files were found with the provided path|Artifact upload failed|Failed to CreateArtifact", Category.ARTIFACT_UPLOAD),
        r("Could not find ", Category.MISSING_DEPENDENCY),
        r("Could not resolve |Cannot resolve external dependency|Failed to resolve:", Category.REPOSITORY_RESOLUTION),
        r("Plugin with id .* not found|Could not get unknown property|Unable to find method|Script compilation error|A problem occurred (evaluating|configuring)|Could not compile (build|settings) file|Configuration .* not found", Category.INVALID_CONFIG),
        r("FileNotFoundException|No such file or directory|File .* does not exist|Could not read script", Category.MISSING_FILE),
        r("FAILURE: Build failed with an exception|BUILD FAILED in|\\* What went wrong", Category.GRADLE_SUMMARY),
        r("Execution failed for task '", Category.GRADLE_SUMMARY),
        r("Process completed with exit code \\d+", Category.PROCESS_EXIT),
    )

    private fun cleanLine(raw: String) = ansi.replace(ts.replace(raw, ""), "").trimEnd()
    private fun rel(p: String) = ws.replace(p.removePrefix("file://"), "")

    fun kotlinCategory(msg: String): Pair<Category, Certainty> = when {
        Regex("Unresolved reference", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> Category.UNRESOLVED_REFERENCE to Certainty.IDENTIFIED
        Regex("type mismatch|incompatible types|Argument type mismatch|Return type mismatch", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> Category.TYPE_MISMATCH to Certainty.IDENTIFIED
        Regex("@Composable invocations", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> Category.COMPOSE_COMPILER to Certainty.IDENTIFIED
        Regex("incompatible version of Kotlin|Cannot access class", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> Category.KOTLIN_VERSION to Certainty.SUSPECTED
        Regex("None of the following|Cannot find a parameter|No value passed|Too many arguments|Overload resolution|No method", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> Category.MISSING_METHOD to Certainty.SUSPECTED
        else -> Category.KOTLIN_COMPILE to Certainty.IDENTIFIED
    }
    private fun javaCategory(msg: String): Pair<Category, Certainty> = when {
        msg.contains("package ") && msg.contains("does not exist") -> Category.MISSING_IMPORT to Certainty.IDENTIFIED
        msg.contains("cannot find symbol") -> Category.UNRESOLVED_REFERENCE to Certainty.IDENTIFIED
        msg.contains("incompatible types") -> Category.TYPE_MISMATCH to Certainty.IDENTIFIED
        else -> Category.JAVA_COMPILE to Certainty.IDENTIFIED
    }
    private fun xmlCategory(file: String, msg: String): Category = when {
        file.endsWith("AndroidManifest.xml") -> Category.MANIFEST
        Regex("resource .*not found", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> Category.RESOURCE_NOT_FOUND
        Regex("not well-formed|parse|must be terminated|unexpected", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> Category.XML_PARSE
        else -> Category.RESOURCE_LINKING
    }
    private fun symbolOf(msg: String) = Regex("Unresolved reference:? '?([A-Za-z_][\\w]*)").find(msg)?.groupValues?.get(1)

    private fun classify(l: String, job: String, step: String?, n: Int): Diagnostic? {
        ktNew.matchEntire(l)?.let { return loc(it.groupValues[1], it.groupValues[2], it.groupValues[3].toInt(), it.groupValues[4].toInt(), it.groupValues[5], job, step, n) }
        ktOld.matchEntire(l)?.let { return loc(it.groupValues[1], it.groupValues[2], it.groupValues[3].toInt(), it.groupValues[4].toInt(), it.groupValues[5], job, step, n) }
        javac.matchEntire(l)?.let { m ->
            val msg = m.groupValues[4]
            val (c, cert) = javaCategory(msg)
            val sev = if (m.groupValues[3] == "warning") Severity.WARNING else c.sev
            return Diagnostic(if (sev == Severity.WARNING) Category.WARNING_GENERIC else c, sev, msg, rel(m.groupValues[1]), m.groupValues[2].toInt(), null, job, step, n, emptyList(), cert)
        }
        xml.matchEntire(l)?.let { m ->
            val f = rel(m.groupValues[1]); val c = xmlCategory(f, m.groupValues[4])
            return Diagnostic(c, c.sev, m.groupValues[4], f, m.groupValues[2].toInt(), m.groupValues[3].toIntOrNull(), job, step, n, emptyList(), Certainty.IDENTIFIED)
        }
        gradleFile.find(l)?.let { m ->
            return Diagnostic(Category.INVALID_CONFIG, Category.INVALID_CONFIG.sev, l, rel(m.groupValues[1]), m.groupValues[2].toInt(), null, job, step, n, emptyList(), Certainty.IDENTIFIED)
        }
        val body = l.removePrefix("##[error]")
        for (rule in rules) if (rule.re.containsMatchIn(body)) {
            val sev = rule.cat.sev
            return Diagnostic(rule.cat, sev, body.trim(), null, null, null, job, step, n, emptyList(), if (rule.cat.wrapper) Certainty.SUSPECTED else rule.cert)
        }
        if (warnLine.containsMatchIn(l)) return Diagnostic(Category.WARNING_GENERIC, Severity.WARNING, l.removePrefix("##[warning]"), null, null, null, job, step, n, emptyList(), Certainty.IDENTIFIED)
        return null
    }

    private fun loc(level: String, path: String, line: Int, col: Int, msg: String, job: String, step: String?, n: Int): Diagnostic {
        if (level == "w") return Diagnostic(Category.WARNING_GENERIC, Severity.WARNING, msg, rel(path), line, col, job, step, n, emptyList(), Certainty.IDENTIFIED)
        val (c, cert) = kotlinCategory(msg)
        return Diagnostic(c, c.sev, msg, rel(path), line, col, job, step, n, emptyList(), cert, symbol = symbolOf(msg))
    }

    private class Mut(var d: Diagnostic, val ctx: MutableList<String>, var left: Int)

    fun analyze(lines: Sequence<String>, job: String, maxStored: Int = 600): Analysis {
        val found = ArrayList<Mut>()
        val pending = ArrayList<Mut>()
        val prev = ArrayDeque<String>()
        val failedTasks = LinkedHashSet<String>()
        var step: String? = null
        var n = 0; var errors = 0; var warnings = 0
        for (raw in lines) {
            n++
            val l = cleanLine(raw)
            if (pending.isNotEmpty() && l.isNotBlank()) {
                for (p in pending) { p.ctx.add(l); p.left-- }
                pending.removeAll { it.left <= 0 }
            }
            if (l.startsWith("##[group]")) { step = l.removePrefix("##[group]"); continue }
            if (l.startsWith("##[endgroup]")) continue
            failedTask.find(l)?.let { m -> failedTasks.add(m.groupValues[1].ifEmpty { m.groupValues[2] }) }
            val d = classify(l, job, step, n)
            if (d != null) {
                if (d.category.wrapper) Unit else if (d.isWarning) warnings++ else errors++
                if (found.size < maxStored) {
                    val m = Mut(d, (prev.toList() + l).toMutableList(), if (d.isWarning) 0 else 3)
                    found.add(m); if (m.left > 0) pending.add(m)
                }
            }
            prev.addLast(l); if (prev.size > 2) prev.removeFirst()
        }
        val grouped = LinkedHashMap<String, Mut>(); val counts = HashMap<String, Int>()
        for (m in found) { grouped.putIfAbsent(m.d.key, m); counts[m.d.key] = (counts[m.d.key] ?: 0) + 1 }
        val list = grouped.values.map { it.d.copy(context = it.ctx.take(8), count = counts[it.d.key] ?: 1) }
        val root = list.filter { !it.isWarning && !it.category.wrapper }.minByOrNull { it.logLine }
        val marked = list.map { d ->
            val casc = d.category.wrapper ||
                (!d.isWarning && root != null && d !== root && root.category.fundamental && !d.category.fundamental && d.logLine > root.logLine)
            d.copy(cascading = casc)
        }
        val finalRoot = marked.firstOrNull { it.logLine == root?.logLine && it.key == root?.key }
        return Analysis(marked, errors, warnings, finalRoot, failedTasks.toList())
    }
}
