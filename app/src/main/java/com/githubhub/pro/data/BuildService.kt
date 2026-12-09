package com.githubhub.pro.data

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.githubhub.pro.data.local.HubDao
import com.githubhub.pro.data.local.ReportEntity
import com.githubhub.pro.data.remote.Job
import com.githubhub.pro.data.remote.Run
import com.githubhub.pro.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.time.Duration
import java.time.Instant

data class RunAnalysis(
    val owner: String, val repoName: String, val run: Run, val jobs: List<Job>, val diags: List<Diagnostic>,
    val report: ReportEntity, val logs: Map<Long, File>, val notes: List<String>, val analysis: List<Analysis>,
)

object LogFiles {
    /** Streams a log file and returns matching (lineNumber, text) pairs; never loads the whole file. mode: 0 all, 1 errors, 2 warnings. */
    fun read(f: File, query: String, mode: Int, skip: Int, limit: Int): Pair<List<Pair<Int, String>>, Boolean> {
        val out = ArrayList<Pair<Int, String>>(); var skipped = 0; var more = false; var n = 0
        f.bufferedReader().useLines { seq ->
            for (raw in seq) {
                n++
                val l = raw.replace(Regex("^\\d{4}-\\d\\d-\\d\\dT[\\d:.]+Z "), "")
                val ok = when (mode) {
                    1 -> l.contains("##[error]") || l.startsWith("e: ") || l.contains("error:", true) || l.contains("FAILED") || l.contains("Exception")
                    2 -> l.contains("##[warning]") || l.startsWith("w: ") || l.contains("warning:", true)
                    else -> true
                } && (query.isBlank() || l.contains(query, true))
                if (!ok) continue
                if (skipped < skip) { skipped++; continue }
                if (out.size >= limit) { more = true; break }
                out += n to l
            }
        }
        return out to more
    }
}

class BuildService(private val repo: GitHubRepo, private val dao: HubDao) {
    fun durationSec(r: Run): Long {
        if (r.status != "completed") return 0
        return runCatching { Duration.between(Instant.parse(r.startedAt ?: r.createdAt), Instant.parse(r.updatedAt)).seconds }.getOrDefault(0)
    }

    suspend fun analyze(o: String, name: String, run: Run): RunAnalysis = withContext(Dispatchers.IO) {
        val jobs = repo.jobs(o, name, run.id)
        val notes = ArrayList<String>(); val diags = ArrayList<Diagnostic>(); val logs = HashMap<Long, File>(); val results = ArrayList<Analysis>()
        val failedJobs = jobs.filter { it.conclusion in setOf("failure", "timed_out", "cancelled") }
        var errors = 0; var warnings = 0
        for (j in failedJobs) {
            val f = repo.downloadJobLog(o, name, j.id)
            if (f == null) { notes += "Log for job '${j.name}' is not available (not started, expired or deleted)."; continue }
            logs[j.id] = f
            val a = f.useLines { LogAnalyzer.analyze(it, j.name) }
            results += a; diags += a.diagnostics; errors += a.errorCount; warnings += a.warningCount
            if (a.diagnostics.none { !it.isWarning }) notes += "Job '${j.name}' failed but no known error pattern matched. Open the full log."
        }
        if (run.conclusion == "failure" && jobs.isEmpty()) {
            diags += Diagnostic(Category.WORKFLOW_YAML, Severity.CRITICAL, "The run failed before any job started.", null, null, null, "-", null, 0, emptyList(), Certainty.SUSPECTED)
            errors++
            notes += "No jobs exist for this run; this usually means the workflow file is invalid. GitHub shows the error on the run page."
        }
        notes += "Warnings are counted from failed jobs' logs only."
        var artBytes = 0L
        if (run.conclusion == "success") artBytes = runCatching { repo.artifacts(o, name, run.id).filter { !it.expired }.sumOf { it.sizeBytes } }.getOrDefault(0)
        val failedSteps = failedJobs.flatMap { j -> j.steps.filter { it.conclusion == "failure" }.map { "${j.name} / ${it.name}" } }
        val root = diags.filter { !it.isWarning && !it.category.wrapper }.minByOrNull { it.logLine }
        val rootTitle = root?.category?.label ?: diags.firstOrNull { !it.isWarning }?.category?.label
        val dur = durationSec(run)
        val repoFull = "$o/$name"
        val text = buildString {
            appendLine("BUILD REPORT - $repoFull run #${run.runNumber} (id ${run.id})")
            appendLine("1. Overview: branch ${run.headBranch}, commit ${run.headSha.take(7)}, event ${run.event}")
            appendLine("2. Status: ${run.status} / ${run.conclusion ?: "n/a"}")
            appendLine("3. Total jobs: ${jobs.size}")
            appendLine("4. Successful jobs: ${jobs.count { it.conclusion == "success" }}")
            appendLine("5. Failed jobs: ${failedJobs.size} ${failedJobs.joinToString { it.name }}")
            appendLine("6. Failed steps: ${failedSteps.ifEmpty { listOf("none") }.joinToString("; ")}")
            appendLine("7. Detected errors: $errors   8. Warnings: $warnings")
            appendLine("9. Root cause: " + (root?.let { "[${it.certainty}] ${it.category.label}: ${it.message}" + (it.file?.let { f -> " at $f:${it.line}" } ?: "") + "\n   Why: ${it.category.cause}" } ?: "not established from available logs"))
            appendLine("10. Recommended fix: ${root?.category?.fix ?: "Open the full log and inspect the failed step."}")
            appendLine("11. Artifacts: " + if (run.conclusion == "success") (if (artBytes > 0) "$artBytes bytes available" else "none found") else "not applicable")
            appendLine("12. Duration: ${dur}s")
            notes.forEach { appendLine("Note: $it") }
            appendLine(); appendLine("Diagnostics:")
            diags.filter { !it.isWarning }.take(60).forEach { d ->
                appendLine("- [${d.severity}] ${d.category.label}${if (d.cascading) " (cascading)" else ""} x${d.count}: ${d.message}" + (d.file?.let { " @ $it:${d.line}" } ?: "") + " (job ${d.job}, log line ${d.logLine})")
            }
        }
        val rep = ReportEntity(repoFull, run.id, run.runNumber, run.headBranch ?: "", run.headSha, run.status ?: "", run.conclusion, dur,
            jobs.size, failedJobs.size, failedSteps.joinToString("; "), errors, warnings, rootTitle, root?.message, artBytes,
            diags.filter { it.blocksBuild }.map { it.key }.distinct().joinToString("\n"), text, System.currentTimeMillis())
        dao.saveReport(rep)
        RunAnalysis(o, name, run, jobs, diags, rep, logs, notes, results)
    }

    fun exportText(r: ReportEntity, out: OutputStream) { out.write(r.reportText.toByteArray()) }

    fun exportPdf(r: ReportEntity, out: OutputStream) {
        val doc = PdfDocument(); val paint = Paint().apply { textSize = 10f }
        val lines = r.reportText.split("\n").flatMap { it.chunked(90) }
        var page: PdfDocument.Page? = null; var y = 0f; var pageNo = 0
        for (l in lines) {
            if (page == null || y > 800f) {
                page?.let { doc.finishPage(it) }
                page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNo).create()); y = 40f
            }
            page!!.canvas.drawText(l, 30f, y, paint); y += 14f
        }
        page?.let { doc.finishPage(it) }
        doc.writeTo(out); doc.close()
    }

    /** Compare two stored reports using only data both have. */
    fun compare(a: ReportEntity, b: ReportEntity): List<String> {
        val ka = a.diagKeys.split("\n").filter { it.isNotBlank() }.toSet(); val kb = b.diagKeys.split("\n").filter { it.isNotBlank() }.toSet()
        val fixed = ka - kb; val added = kb - ka
        return buildList {
            add("Status: ${a.conclusion ?: a.status} -> ${b.conclusion ?: b.status}")
            add("Commit: ${a.sha.take(7)} -> ${b.sha.take(7)}   Branch: ${a.branch} -> ${b.branch}")
            add("Duration: ${a.durationSec}s -> ${b.durationSec}s")
            add("Errors: ${a.errors} -> ${b.errors}   Warnings: ${a.warnings} -> ${b.warnings}")
            add("Failed jobs: ${a.failedJobs} -> ${b.failedJobs}")
            if (a.artifactBytes > 0 || b.artifactBytes > 0) add("Artifact size: ${a.artifactBytes} -> ${b.artifactBytes} bytes")
            add("Fixed by newer build: ${fixed.size}" + fixed.take(10).joinToString("") { "\n   - " + it.substringAfterLast('|') })
            add("Introduced in newer build: ${added.size}" + added.take(10).joinToString("") { "\n   + " + it.substringAfterLast('|') })
        }
    }
}
