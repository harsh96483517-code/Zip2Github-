package com.githubhub.pro.domain

data class ProjectInfo(
    val modules: List<String>, val gradleVersion: String?, val agpVersion: String?, val kotlinVersion: String?,
    val compileSdk: String?, val minSdk: String?, val targetSdk: String?, val compose: Boolean?,
    val files: Map<String, Boolean>, val tasks: List<String>, val workflows: List<String>,
    val kotlinFiles: Int, val javaFiles: Int, val xmlFiles: Int, val ready: Boolean, val problems: List<String>,
)

object Inspector {
    /** treePaths: all file paths of the repo; texts: contents of the key files that exist (by path). */
    fun inspect(treePaths: List<String>, texts: Map<String, String>): ProjectInfo {
        fun has(p: String) = treePaths.any { it == p }
        val settingsPath = listOf("settings.gradle.kts", "settings.gradle").firstOrNull { has(it) }
        val settings = settingsPath?.let { texts[it] }.orEmpty()
        val modules = Regex("""include\s*\(?([^)\n]*)""").findAll(settings).flatMap { m ->
            Regex("""["':]+([\w\-:.]+)["']""").findAll(m.groupValues[1]).map { it.groupValues[1].trimStart(':') }
        }.toList().ifEmpty { Regex("""["']:([\w\-:.]+)["']""").findAll(settings).map { it.groupValues[1] }.toList() }.distinct()
        val allGradle = texts.filterKeys { it.endsWith(".gradle") || it.endsWith(".gradle.kts") || it.endsWith(".toml") }.values.joinToString("\n")
        fun first(re: String) = Regex(re).find(allGradle)?.groupValues?.get(1)
        val wrapper = texts["gradle/wrapper/gradle-wrapper.properties"].orEmpty()
        val gradle = Regex("""gradle-([\d.]+(?:-[\w.]+)?)-(?:bin|all)\.zip""").find(wrapper)?.groupValues?.get(1)
        val agp = first("""com\.android\.(?:application|library)["']?\)?\s*(?:version\s*)?["']([\d.]+(?:-[\w.]+)?)["']""")
            ?: first("""com\.android\.tools\.build:gradle:([\d.]+)""") ?: first("""(?m)^\s*agp\s*=\s*["']([\d.]+)["']""")
        val kotlin = first("""kotlin\(["']android["']\)\s*version\s*["']([\d.]+)["']""")
            ?: first("""org\.jetbrains\.kotlin\.android["']?\)?\s*version\s*["']([\d.]+)["']""")
            ?: first("""kotlin-gradle-plugin:([\d.]+)""") ?: first("""(?m)^\s*kotlin\s*=\s*["']([\d.]+)["']""")
        val compile = first("""compileSdk(?:Version)?\s*=?\s*\(?(\d+)""")
        val min = first("""minSdk(?:Version)?\s*=?\s*\(?(\d+)""")
        val target = first("""targetSdk(?:Version)?\s*=?\s*\(?(\d+)""")
        val compose = if (allGradle.isBlank()) null else Regex("""compose\s*=\s*true""").containsMatchIn(allGradle)
        val workflows = treePaths.filter { it.startsWith(".github/workflows/") && (it.endsWith(".yml") || it.endsWith(".yaml")) }
        val manifests = treePaths.filter { it.endsWith("AndroidManifest.xml") }
        val files = linkedMapOf(
            "settings.gradle(.kts)" to (settingsPath != null),
            "build.gradle(.kts)" to treePaths.any { it == "build.gradle" || it == "build.gradle.kts" },
            "gradle.properties" to has("gradle.properties"),
            "gradle-wrapper.properties" to has("gradle/wrapper/gradle-wrapper.properties"),
            "gradlew" to has("gradlew"),
            "AndroidManifest.xml" to manifests.isNotEmpty(),
            "app module" to treePaths.any { it.startsWith("app/") },
            "GitHub Actions workflow" to workflows.isNotEmpty(),
        )
        val tasks = if (files["AndroidManifest.xml"] == true) listOf("assembleDebug", "assembleRelease", "bundleRelease", "testDebugUnitTest", "lint") else emptyList()
        val problems = mutableListOf<String>()
        if (settingsPath == null) problems += "No settings.gradle(.kts) found."
        if (manifests.isEmpty()) problems += "No AndroidManifest.xml found."
        if (!has("gradlew") && gradle == null) problems += "No Gradle wrapper: the workflow must install Gradle itself."
        if (workflows.isEmpty()) problems += "No GitHub Actions workflow found; create one from a template."
        if (compile == null && allGradle.isNotBlank()) problems += "compileSdk not detected (may be defined in a version catalog or convention plugin)."
        return ProjectInfo(
            modules, gradle, agp, kotlin, compile, min, target, compose, files, tasks, workflows,
            treePaths.count { it.endsWith(".kt") }, treePaths.count { it.endsWith(".java") }, treePaths.count { it.endsWith(".xml") },
            problems.none { it.startsWith("No settings") || it.startsWith("No AndroidManifest") || it.startsWith("No GitHub") }, problems,
        )
    }
    val keyFiles = listOf("settings.gradle", "settings.gradle.kts", "build.gradle", "build.gradle.kts", "app/build.gradle", "app/build.gradle.kts",
        "gradle.properties", "gradle/wrapper/gradle-wrapper.properties", "gradle/libs.versions.toml")
}
