package com.githubhub.pro

import com.githubhub.pro.domain.*
import org.junit.Assert.*
import org.junit.Test

class AnalyzerTest {
    private fun run(vararg l: String) = LogAnalyzer.analyze(l.asSequence(), "build")

    @Test fun kotlinUnresolvedReferenceHasFileLineColumn() {
        val a = run(
            "2024-05-01T10:00:00.0000000Z ##[group]Run ./gradlew assembleDebug",
            "2024-05-01T10:00:05.0000000Z e: file:///home/runner/work/app/app/app/src/main/java/com/x/MainActivity.kt:42:13 Unresolved reference: remember",
        )
        val d = a.diagnostics.single()
        assertEquals(Category.UNRESOLVED_REFERENCE, d.category)
        assertEquals("app/src/main/java/com/x/MainActivity.kt", d.file); assertEquals(42, d.line); assertEquals(13, d.col)
        assertEquals("remember", d.symbol); assertEquals("Run ./gradlew assembleDebug", d.step)
    }
    @Test fun wrappersAreNeverRootCauseAndAreCascading() {
        val a = run("e: file:///w/work/r/r/A.kt:1:1 Type mismatch: inferred type is String but Int was expected",
            "> Task :app:compileDebugKotlin FAILED", "FAILURE: Build failed with an exception.", "##[error]Process completed with exit code 1.")
        assertEquals(Category.TYPE_MISMATCH, a.root?.category)
        assertTrue(a.diagnostics.filter { it.category.wrapper }.all { it.cascading })
        assertEquals(listOf(":app:compileDebugKotlin"), a.failedTasks)
    }
    @Test fun earliestMeaningfulFailureWinsAndFundamentalErrorsCascade() {
        val a = run("Could not find com.foo:bar:1.0.", "e: file:///w/work/r/r/A.kt:3:1 Unresolved reference: Bar")
        assertEquals(Category.MISSING_DEPENDENCY, a.root?.category)
        assertTrue(a.diagnostics.first { it.category == Category.UNRESOLVED_REFERENCE }.cascading)
    }
    @Test fun duplicatesAreGroupedWithCount() {
        val l = "e: file:///w/work/r/r/A.kt:3:1 Unresolved reference: x"
        val a = run(l, l, l)
        assertEquals(1, a.diagnostics.size); assertEquals(3, a.diagnostics[0].count)
    }
    @Test fun warningsAreSeparatedAndDoNotBlock() {
        val a = run("w: file:///w/work/r/r/A.kt:3:1 Parameter 'x' is never used")
        assertEquals(1, a.warningCount); assertEquals(0, a.errorCount); assertFalse(a.diagnostics[0].blocksBuild); assertNull(a.root)
    }
    @Test fun classifiesCommonInfrastructureErrors() {
        assertEquals(Category.JAVA_VERSION, run("Android Gradle plugin requires Java 17 to run. You are currently using Java 11.").root?.category)
        assertEquals(Category.OOM, run("java.lang.OutOfMemoryError: Java heap space").root?.category)
        assertEquals(Category.DUPLICATE_CLASS, run("Duplicate class a.B found in modules x and y").root?.category)
        assertEquals(Category.SDK_VERSION, run("SDK location not found. Define a valid SDK location").root?.category)
        assertEquals(Category.ARTIFACT_UPLOAD, run("Error: No files were found with the provided path: app/build").root?.category)
        assertEquals(Category.NETWORK, run("Could not GET 'https://x'. Read timed out").root?.category)
    }
    @Test fun aaptResourceErrorParsed() {
        val d = run("/w/work/r/r/app/src/main/res/layout/a.xml:12: error: resource drawable/foo (aka x:drawable/foo) not found.").root!!
        assertEquals(Category.RESOURCE_NOT_FOUND, d.category); assertEquals(12, d.line)
    }
}
