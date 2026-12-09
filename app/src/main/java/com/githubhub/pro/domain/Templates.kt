package com.githubhub.pro.domain

data class TemplateOptions(val jdk: Int = 17, val task: String = "assembleDebug", val module: String = "app", val artifactPath: String = "**/build/outputs/apk/**/*.apk", val useWrapper: Boolean = true, val name: String = "Android Build")

enum class WorkflowTemplate(val label: String, val defaultTask: String, val defaultArtifact: String) {
    DEBUG_APK("Android Debug APK", "assembleDebug", "**/build/outputs/apk/debug/*.apk"),
    RELEASE_APK("Android Release APK", "assembleRelease", "**/build/outputs/apk/release/*.apk"),
    AAB("Android AAB", "bundleRelease", "**/build/outputs/bundle/release/*.aab"),
    MULTI_MODULE("Multi-module Android project", "assemble", "**/build/outputs/apk/**/*.apk"),
    TESTS("Gradle test execution", "testDebugUnitTest", "**/build/reports/tests/**"),
    ARTIFACT_ONLY("APK artifact publishing", "assembleDebug", "**/build/outputs/apk/**/*.apk");

    fun render(o: TemplateOptions): String {
        val gradle = if (o.useWrapper) "./gradlew" else "gradle"
        val task = if (module(o).isEmpty()) o.task else when (this) { MULTI_MODULE -> o.task; else -> ":${module(o)}:${o.task}" }
        val signing = if (this == RELEASE_APK || this == AAB) """
          # Signing values come from GitHub Secrets (never put credentials in YAML):
          # KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD
      - name: Decode keystore
        if: ${'$'}{{ secrets.KEYSTORE_BASE64 != '' }}
        run: |
          echo "${'$'}{{ secrets.KEYSTORE_BASE64 }}" | base64 -d > "${'$'}RUNNER_TEMP/release.keystore"
          echo "KEYSTORE_PATH=${'$'}RUNNER_TEMP/release.keystore" >> "${'$'}GITHUB_ENV"
""" else ""
        val env = if (this == RELEASE_APK || this == AAB) """
        env:
          KEYSTORE_PASSWORD: ${'$'}{{ secrets.KEYSTORE_PASSWORD }}
          KEY_ALIAS: ${'$'}{{ secrets.KEY_ALIAS }}
          KEY_PASSWORD: ${'$'}{{ secrets.KEY_PASSWORD }}""" else ""
        return """name: ${o.name}
on:
  workflow_dispatch:
  push:
    branches: [ main ]
jobs:
  build:
    runs-on: ubuntu-latest
    timeout-minutes: 40
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '${o.jdk}'
${if (o.useWrapper) "      - uses: gradle/actions/setup-gradle@v4\n      - run: chmod +x ./gradlew\n" else "      - uses: gradle/actions/setup-gradle@v4\n        with:\n          gradle-version: '8.7'\n"}$signing      - name: Run Gradle
        run: $gradle $task --stacktrace$env
      - uses: actions/upload-artifact@v4
        if: always()
        with:
          name: ${name.lowercase()}-output
          path: ${o.artifactPath}
          if-no-files-found: warn
"""
    }
    private fun module(o: TemplateOptions) = o.module.trim(':', ' ')
}
