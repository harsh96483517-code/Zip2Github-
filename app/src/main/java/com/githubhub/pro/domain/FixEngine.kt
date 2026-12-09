package com.githubhub.pro.domain

enum class Confidence { HIGH, MEDIUM, LOW }

data class Patch(
    val path: String, val before: String, val after: String,
    val explanation: String, val confidence: Confidence,
)

/** Local rule-based fix proposals. Never applies anything: the UI shows a diff and needs user approval. */
object FixEngine {
    val importMap: Map<String, String> = mapOf(
        "Modifier" to "androidx.compose.ui.Modifier", "Composable" to "androidx.compose.runtime.Composable",
        "remember" to "androidx.compose.runtime.remember", "mutableStateOf" to "androidx.compose.runtime.mutableStateOf",
        "getValue" to "androidx.compose.runtime.getValue", "setValue" to "androidx.compose.runtime.setValue",
        "LaunchedEffect" to "androidx.compose.runtime.LaunchedEffect", "collectAsState" to "androidx.compose.runtime.collectAsState",
        "Column" to "androidx.compose.foundation.layout.Column", "Row" to "androidx.compose.foundation.layout.Row",
        "Box" to "androidx.compose.foundation.layout.Box", "Spacer" to "androidx.compose.foundation.layout.Spacer",
        "padding" to "androidx.compose.foundation.layout.padding", "fillMaxSize" to "androidx.compose.foundation.layout.fillMaxSize",
        "fillMaxWidth" to "androidx.compose.foundation.layout.fillMaxWidth", "LazyColumn" to "androidx.compose.foundation.lazy.LazyColumn",
        "Text" to "androidx.compose.material3.Text", "Button" to "androidx.compose.material3.Button",
        "Scaffold" to "androidx.compose.material3.Scaffold", "MaterialTheme" to "androidx.compose.material3.MaterialTheme",
        "Color" to "androidx.compose.ui.graphics.Color", "dp" to "androidx.compose.ui.unit.dp", "sp" to "androidx.compose.ui.unit.sp",
        "Context" to "android.content.Context", "Intent" to "android.content.Intent", "Uri" to "android.net.Uri",
        "Bundle" to "android.os.Bundle", "Log" to "android.util.Log", "Toast" to "android.widget.Toast",
        "Dispatchers" to "kotlinx.coroutines.Dispatchers", "launch" to "kotlinx.coroutines.launch",
        "withContext" to "kotlinx.coroutines.withContext", "StateFlow" to "kotlinx.coroutines.flow.StateFlow",
        "MutableStateFlow" to "kotlinx.coroutines.flow.MutableStateFlow", "viewModelScope" to "androidx.lifecycle.viewModelScope",
        "ViewModel" to "androidx.lifecycle.ViewModel", "File" to "java.io.File", "IOException" to "java.io.IOException",
    )

    fun addImport(src: String, fqn: String): String? {
        if (Regex("^import ${Regex.escape(fqn)}\\s*$", RegexOption.MULTILINE).containsMatchIn(src)) return null
        val lines = src.split("\n").toMutableList()
        val lastImport = lines.indexOfLast { it.startsWith("import ") }
        val pkg = lines.indexOfFirst { it.startsWith("package ") }
        val at = when { lastImport >= 0 -> lastImport + 1; pkg >= 0 -> pkg + 1; else -> 0 }
        if (lastImport < 0 && pkg >= 0) lines.add(at, "")
        lines.add(if (lastImport < 0 && pkg >= 0) at + 1 else at, "import $fqn")
        return lines.joinToString("\n")
    }

    fun appendProperty(src: String, key: String, value: String): String? {
        if (Regex("^\\s*${Regex.escape(key)}\\s*=", RegexOption.MULTILINE).containsMatchIn(src)) return null
        return src.trimEnd('\n') + "\n$key=$value\n"
    }

    fun bumpJavaVersion(yaml: String, to: Int): String? {
        val re = Regex("(java-version:\\s*['\"]?)(\\d+)(['\"]?)")
        if (!re.containsMatchIn(yaml)) return null
        val out = re.replace(yaml) { m -> if ((m.groupValues[2].toIntOrNull() ?: to) < to) "${m.groupValues[1]}$to${m.groupValues[3]}" else m.value }
        return out.takeIf { it != yaml }
    }

    /** Which file does this diagnostic need? Returns repo-relative paths to fetch. */
    fun filesNeeded(d: Diagnostic, workflowPaths: List<String>): List<String> = when (d.category) {
        Category.UNRESOLVED_REFERENCE, Category.MISSING_IMPORT -> listOfNotNull(d.file?.takeIf { it.endsWith(".kt") })
        Category.OOM, Category.AGP -> listOf("gradle.properties")
        Category.JAVA_VERSION -> workflowPaths
        Category.MISSING_DEPENDENCY, Category.RESOURCE_LINKING, Category.INVALID_CONFIG -> listOf("gradle.properties")
        else -> emptyList()
    }

    fun propose(d: Diagnostic, files: Map<String, String>): Patch? {
        when (d.category) {
            Category.UNRESOLVED_REFERENCE, Category.MISSING_IMPORT -> {
                val path = d.file ?: return null; val src = files[path] ?: return null
                val sym = d.symbol ?: return null; val fqn = importMap[sym] ?: return null
                val out = addImport(src, fqn) ?: return null
                return Patch(path, src, out, "Add import $fqn for '$sym'. This is a heuristic match on the symbol name; verify it is the class you intended.", Confidence.MEDIUM)
            }
            Category.OOM -> {
                val src = files["gradle.properties"] ?: return null
                if (Regex("org\\.gradle\\.jvmargs").containsMatchIn(src)) {
                    val out = Regex("^org\\.gradle\\.jvmargs=.*$", RegexOption.MULTILINE).replace(src, "org.gradle.jvmargs=-Xmx4g -Dfile.encoding=UTF-8")
                    return out.takeIf { it != src }?.let { Patch("gradle.properties", src, it, "Raise Gradle daemon heap to 4 GB.", Confidence.MEDIUM) }
                }
                return appendProperty(src, "org.gradle.jvmargs", "-Xmx4g -Dfile.encoding=UTF-8")?.let { Patch("gradle.properties", src, it, "Set Gradle daemon heap to 4 GB.", Confidence.MEDIUM) }
            }
            Category.RESOURCE_LINKING, Category.AGP, Category.MISSING_DEPENDENCY, Category.INVALID_CONFIG -> {
                if (!d.message.contains("AndroidX", true)) return null
                val src = files["gradle.properties"] ?: ""
                return appendProperty(src, "android.useAndroidX", "true")?.let { Patch("gradle.properties", src, it, "The log says AndroidX dependencies are used while android.useAndroidX is off; enable it.", Confidence.HIGH) }
            }
            Category.JAVA_VERSION -> {
                val need = Regex("(?:requires|Java|major version|release) (\\d{2})").find(d.message)?.groupValues?.get(1)?.toIntOrNull()
                    ?: Regex("major version (\\d+)").find(d.message)?.groupValues?.get(1)?.toIntOrNull()?.let { it - 44 } ?: return null
                for ((p, c) in files) {
                    val out = bumpJavaVersion(c, need) ?: continue
                    return Patch(p, c, out, "Set setup-java java-version to $need as required by the error.", Confidence.MEDIUM)
                }
                return null
            }
            else -> return null
        }
    }
}
