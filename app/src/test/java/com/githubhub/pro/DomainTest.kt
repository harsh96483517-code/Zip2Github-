package com.githubhub.pro

import com.githubhub.pro.domain.*
import org.junit.Assert.*
import org.junit.Test

class DomainTest {
    @Test fun zipSlipPathsAreRejected() {
        assertNull(ZipSafety.safePath("../evil.txt")); assertNull(ZipSafety.safePath("a/../../b")); assertNull(ZipSafety.safePath("/etc/passwd"))
        assertNull(ZipSafety.safePath("C:/x")); assertNull(ZipSafety.safePath("a\\b"))
        assertEquals("a/b.txt", ZipSafety.safePath("./a//b.txt")); assertEquals(".github/x.yml", ZipSafety.safePath(".github/x.yml"))
    }
    @Test fun addImportInsertsAfterLastImportAndIsIdempotent() {
        val src = "package a\n\nimport b.C\n\nclass X"
        val out = FixEngine.addImport(src, "androidx.compose.runtime.remember")!!
        assertTrue(out.contains("import b.C\nimport androidx.compose.runtime.remember"))
        assertNull(FixEngine.addImport(out, "androidx.compose.runtime.remember"))
    }
    @Test fun proposeImportFixIsMediumConfidence() {
        val d = Diagnostic(Category.UNRESOLVED_REFERENCE, Severity.HIGH, "Unresolved reference: remember", "A.kt", 1, 1, "j", null, 1, emptyList(), Certainty.IDENTIFIED, symbol = "remember")
        val p = FixEngine.propose(d, mapOf("A.kt" to "package a\nimport b.C\nfun f(){}"))!!
        assertEquals(Confidence.MEDIUM, p.confidence); assertTrue(p.after.contains("import androidx.compose.runtime.remember"))
        assertNull(FixEngine.propose(d.copy(symbol = "totallyUnknown"), mapOf("A.kt" to "x")))
    }
    @Test fun javaVersionBumpOnlyRaises() {
        assertEquals("java-version: '17'", FixEngine.bumpJavaVersion("java-version: '11'", 17))
        assertNull(FixEngine.bumpJavaVersion("java-version: '21'", 17))
    }
    @Test fun blobShaMatchesGit() {
        assertEquals("ce013625030ba8dba906f756967f9e9ca394464a", GitHash.blobSha("hello\n".toByteArray()))
        assertEquals("e69de29bb2d1d6434b8b29ae775ad8c2e48c5391", GitHash.blobSha(ByteArray(0)))
    }
    @Test fun diffMarksChangedLines() {
        val d = Diff.lines("a\nb\nc", "a\nB\nc")
        assertTrue(d.contains(DiffLine('-', "b"))); assertTrue(d.contains(DiffLine('+', "B")))
    }
    @Test fun inspectorDoesNotInventValues() {
        val i = Inspector.inspect(listOf("settings.gradle.kts", "app/src/main/AndroidManifest.xml"), mapOf("settings.gradle.kts" to "include(\":app\")"))
        assertEquals(listOf("app"), i.modules); assertNull(i.agpVersion); assertNull(i.gradleVersion); assertNull(i.compileSdk)
        assertFalse(i.ready)
    }
    @Test fun inspectorReadsVersions() {
        val i = Inspector.inspect(listOf("settings.gradle.kts", "app/build.gradle.kts", ".github/workflows/b.yml", "app/src/main/AndroidManifest.xml"),
            mapOf("settings.gradle.kts" to "include(\":app\")", "app/build.gradle.kts" to "compileSdk = 34\nminSdk = 26\ntargetSdk = 34\ncompose = true", "build.gradle.kts" to "id(\"com.android.application\") version \"8.5.2\" apply false",
                "gradle/wrapper/gradle-wrapper.properties" to "distributionUrl=https\\://services.gradle.org/distributions/gradle-8.7-bin.zip"))
        assertEquals("34", i.compileSdk); assertEquals("8.5.2", i.agpVersion); assertEquals("8.7", i.gradleVersion); assertTrue(i.ready)
    }
    @Test fun releaseTemplateKeepsCredentialsInSecrets() {
        val y = WorkflowTemplate.RELEASE_APK.render(TemplateOptions(jdk = 17, task = "assembleRelease", module = "app"))
        assertTrue(y.contains("secrets.KEYSTORE_PASSWORD")); assertTrue(y.contains(":app:assembleRelease")); assertTrue(y.contains("java-version: '17'")); assertTrue(y.contains("workflow_dispatch"))
    }
}
