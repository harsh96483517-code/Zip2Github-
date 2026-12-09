@file:OptIn(ExperimentalMaterial3Api::class)
package com.githubhub.pro.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.githubhub.pro.data.LogFiles
import com.githubhub.pro.data.local.ReportEntity
import com.githubhub.pro.data.remote.*
import com.githubhub.pro.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable fun BuildsScreen(vm: MainVm, tab: Int, setTab: (Int) -> Unit) {
    var selDiag by remember { mutableStateOf<Diagnostic?>(null) }
    var logJump by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            Picker("Repository", vm.sel?.fullName ?: "select", vm.repos.map { it.fullName }, { n -> vm.repos.firstOrNull { it.fullName == n }?.let { vm.select(it) } })
            if (vm.sel != null) Picker("Branch", vm.branch, vm.branches.map { it.name }, { vm.setBranch(it) })
        }
        ScrollableTabRow(tab, edgePadding = 8.dp) { listOf("Overview", "Running", "History", "Logs", "Errors", "Artifacts", "Workflows").forEachIndexed { i, t -> Tab(tab == i, { setTab(i) }, text = { Text(t) }) } }
        if (vm.sel == null) { Text("Select a repository to use the Build Center.", Modifier.padding(16.dp)); return@Column }
        when (tab) {
            0 -> OverviewTab(vm, setTab)
            1 -> RunsList(vm, vm.runs.filter { it.status != "completed" }, "No runs are queued or in progress.", setTab)
            2 -> HistoryTab(vm, setTab)
            3 -> LogsTab(vm, logJump)
            4 -> if (selDiag != null) ErrorDetail(vm, selDiag!!, { selDiag = null }, { logJump++; setTab(3) }, setTab) else ErrorsTab(vm, { selDiag = it })
            5 -> ArtifactsTab(vm)
            else -> WorkflowsTab(vm)
        }
    }
}

@Composable fun RunCard(vm: MainVm, run: Run, setTab: (Int) -> Unit) {
    val ctx = LocalContext.current
    HubCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("#${run.runNumber} ${run.name ?: ""}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Chip(statusLabel(run.status, run.conclusion), statusColor(run.status, run.conclusion))
        }
        Mono("run ${run.id}  ${run.headSha.take(7)}  ${run.headBranch}  ${run.event}\nstarted ${run.startedAt ?: run.createdAt}" + if (run.status == "completed") "  duration ${vm.runDuration(run)}s" else "")
        Row {
            if (run.status == "completed") TextButton({ vm.analyze(run); setTab(4) }) { Text("Analyze") } else TextButton({ vm.cancelRun(run) }) { Text("Cancel") }
            if (run.status == "completed" && run.conclusion == "failure") TextButton({ vm.rerun(run, true) }) { Text("Rerun failed") }
            if (run.status == "completed") TextButton({ vm.rerun(run, false) }) { Text("Rerun all") }
            TextButton({ openUrl(ctx, run.htmlUrl) }) { Text("Details") }
        }
    }
}

@Composable fun RunsList(vm: MainVm, runs: List<Run>, empty: String, setTab: (Int) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { IconButtonRefresh { vm.loadBuildData() } }
        if (runs.isEmpty()) item { Text(empty) }
        items(runs, key = { it.id }) { RunCard(vm, it, setTab) }
    }
}

@Composable fun OverviewTab(vm: MainVm, setTab: (Int) -> Unit) {
    var wf by remember(vm.sel?.id, vm.workflows.size) { mutableStateOf(vm.workflows.firstOrNull()) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            HubCard {
                Title("Start build")
                if (vm.workflows.isEmpty()) Text("No workflows found. Create one in the Workflows tab.", style = MaterialTheme.typography.bodySmall)
                else {
                    Picker("Workflow", wf?.name ?: "select", vm.workflows.map { it.name }, { n -> wf = vm.workflows.first { it.name == n } })
                    Text("The workflow must contain 'workflow_dispatch:' under on:.", style = MaterialTheme.typography.bodySmall)
                    Row { Button({ wf?.let { vm.startBuild(it) } }, enabled = wf != null && !vm.busy) { Text("Start build on ${vm.branch}") }; Spacer(Modifier.width(8.dp)); OutlinedButton({ vm.loadBuildData() }) { Text("Refresh") } }
                }
            }
        }
        item { Title("Latest run") }
        vm.runs.firstOrNull()?.let { r -> item { RunCard(vm, r, setTab) } } ?: item { Text("No runs yet for ${vm.branch}.") }
        item {
            HubCard {
                Title("Project inspector"); Button({ vm.inspect() }) { Text("Inspect ${vm.sel?.name}") }
                vm.info?.let { i ->
                    Text(if (i.ready) "Appears ready for a build." else "Not ready: see problems.", color = if (i.ready) Ok else Bad)
                    Mono("Modules: ${i.modules.ifEmpty { listOf("not detected") }.joinToString()}\nGradle: ${i.gradleVersion ?: "not detected"}   AGP: ${i.agpVersion ?: "not detected"}   Kotlin: ${i.kotlinVersion ?: "not detected"}\ncompileSdk ${i.compileSdk ?: "?"}  minSdk ${i.minSdk ?: "?"}  targetSdk ${i.targetSdk ?: "?"}  Compose: ${i.compose ?: "unknown"}\nKotlin ${i.kotlinFiles}  Java ${i.javaFiles}  XML ${i.xmlFiles}\nTasks: ${i.tasks.joinToString().ifEmpty { "none (no manifest)" }}\nWorkflows: ${i.workflows.joinToString().ifEmpty { "none" }}")
                    i.files.forEach { (k, v) -> Text((if (v) "[x] " else "[ ] ") + k, style = MaterialTheme.typography.bodySmall) }
                    i.problems.forEach { Text("! $it", color = Warn, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@Composable fun HistoryTab(vm: MainVm, setTab: (Int) -> Unit) {
    val reports by vm.dao.reports().collectAsState(emptyList())
    var pick by remember { mutableStateOf<List<ReportEntity>>(emptyList()) }
    var filter by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf<ReportEntity?>(null) }
    val ctx = LocalContext.current
    val txtSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { u -> u?.let { shown?.let { r -> vm.exportReport(r, it, false) } } }
    val pdfSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u -> u?.let { shown?.let { r -> vm.exportReport(r, it, true) } } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Title("GitHub runs") ; IconButtonRefresh { vm.loadBuildData() } }
        items(vm.runs, key = { it.id }) { RunCard(vm, it, setTab) }
        item { Title("Saved reports (local)"); OutlinedTextField(filter, { filter = it }, label = { Text("Search/filter (repo, status, error)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        val list = reports.filter { filter.isBlank() || it.reportText.contains(filter, true) || it.repo.contains(filter, true) }
        items(list, key = { it.repo + it.runId }) { r ->
            HubCard(onClick = { shown = r }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(r in pick, { c -> pick = if (c) (pick + r).takeLast(2) else pick - r })
                    Text("${r.repo} #${r.runNumber}", Modifier.weight(1f)); Chip(statusLabel(r.status, r.conclusion), statusColor(r.status, r.conclusion))
                }
                Mono("${r.sha.take(7)} ${r.branch} ${r.durationSec}s errors ${r.errors} warnings ${r.warnings}")
            }
        }
        if (pick.size == 2) item {
            val (x, y) = pick.sortedBy { it.createdAt }
            HubCard { Title("Comparison (older -> newer)"); vm.compareReports(x, y).forEach { Text(it, style = MaterialTheme.typography.bodySmall) } }
        } else item { Text("Tick two reports to compare them.", style = MaterialTheme.typography.bodySmall) }
    }
    shown?.let { r ->
        AlertDialog({ shown = null }, title = { Text("Build report #${r.runNumber}") }, text = { Column(Modifier.verticalScroll(rememberScrollState())) { Mono(r.reportText) } },
            confirmButton = { Row { TextButton({ txtSaver.launch("report_${r.runId}.txt") }) { Text("TXT") }; TextButton({ pdfSaver.launch("report_${r.runId}.pdf") }) { Text("PDF") } } },
            dismissButton = { TextButton({ shown = null }) { Text("Close") } })
    }
}

@Composable fun LogsTab(vm: MainVm, jump: Int) {
    val cur = vm.current
    if (cur == null) { Text("Open History and tap Analyze on a run to load its jobs and logs.", Modifier.padding(16.dp)); return }
    var jobId by remember(cur.run.id) { mutableStateOf(cur.jobs.firstOrNull { it.conclusion == "failure" }?.id ?: cur.jobs.firstOrNull()?.id) }
    val files = remember(cur.run.id) { mutableStateMapOf<Long, File>().apply { putAll(cur.logs) } }
    var q by remember { mutableStateOf("") }; var mode by remember(jump) { mutableIntStateOf(if (jump > 0) 1 else 0) }; var page by remember { mutableIntStateOf(0) }
    var lines by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }; var more by remember { mutableStateOf(false) }; var auto by remember { mutableStateOf(false) }
    val ctx = LocalContext.current; val state = rememberLazyListState()
    val file = jobId?.let { files[it] }
    LaunchedEffect(file, q, mode, page) {
        if (file == null) { lines = emptyList(); return@LaunchedEffect }
        val (l, m) = withContext(Dispatchers.IO) { LogFiles.read(file, q, mode, page * 1000, 1000) }
        lines = l; more = m; if (auto && l.isNotEmpty()) state.scrollToItem(l.size - 1)
    }
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item {
            Text("Run #${cur.run.runNumber}: ${statusLabel(cur.run.status, cur.run.conclusion)}", style = MaterialTheme.typography.titleSmall)
            Text(if (cur.run.status != "completed") "Run is still ${cur.run.status}. GitHub only provides logs for finished steps; load again later." else "Logs are served by GitHub and expire after the repository's retention period.", style = MaterialTheme.typography.bodySmall)
            cur.jobs.forEach { j ->
                HubCard(onClick = { jobId = j.id; page = 0 }) {
                    Row { Text(j.name, Modifier.weight(1f)); Chip(statusLabel(j.status, j.conclusion), statusColor(j.status, j.conclusion)) }
                    j.steps.forEach { s -> Text("${s.number}. ${s.name}  -  ${s.conclusion ?: s.status}", style = MaterialTheme.typography.labelSmall, color = statusColor(s.status, s.conclusion)) }
                    if (files[j.id] == null) TextButton({ vm.op { vm.repo.downloadJobLog(cur.owner, cur.repoName, j.id)?.let { files[j.id] = it; jobId = j.id } ?: vm.say("No log available for this job yet") } }) { Text("Load log") }
                }
            }
            OutlinedTextField(q, { q = it; page = 0 }, label = { Text("Search log") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(mode == 0, { mode = 0; page = 0 }, { Text("All") }); Spacer(Modifier.width(4.dp)); FilterChip(mode == 1, { mode = 1; page = 0 }, { Text("Errors") }); Spacer(Modifier.width(4.dp)); FilterChip(mode == 2, { mode = 2; page = 0 }, { Text("Warnings") })
                Spacer(Modifier.width(8.dp)); Checkbox(auto, { auto = it }); Text("Auto-scroll", style = MaterialTheme.typography.labelSmall)
            }
            Row {
                if (page > 0) TextButton({ page-- }) { Text("Prev") }; if (more) TextButton({ page++ }) { Text("Next 1000") }
                TextButton({ copyText(ctx, lines.joinToString("\n") { it.second }) }) { Text("Copy shown") }
                file?.let { f -> TextButton({ shareFile(ctx, f) }) { Text("Share full log") } }
            }
            if (file == null) Text("Select a job and load its log.", style = MaterialTheme.typography.bodySmall)
        }
        items(lines) { (n, t) ->
            val c = when { t.contains("error", true) || t.startsWith("e: ") -> Bad; t.contains("warning", true) || t.startsWith("w: ") -> Warn; t.startsWith("##[group]") -> Info; else -> Color.Unspecified }
            Mono("$n  $t", color = c)
        }
    }
}

@Composable fun ErrorsTab(vm: MainVm, pick: (Diagnostic) -> Unit) {
    val cur = vm.current
    if (cur == null) { Text("No analysis yet. Open History and tap Analyze on a finished run.", Modifier.padding(16.dp)); return }
    var byFile by remember { mutableStateOf(false) }; var warnings by remember { mutableStateOf(false) }
    val ds = cur.diags.filter { warnings || !it.isWarning }.sortedWith(compareBy({ it.severity }, { it.logLine }))
    val root = cur.diags.filter { !it.isWarning && !it.category.wrapper }.minByOrNull { it.logLine }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            HubCard {
                Title(if (cur.run.conclusion == "success") "BUILD SUCCEEDED" else "BUILD ${(cur.run.conclusion ?: cur.run.status ?: "").uppercase()}")
                Text("Errors ${cur.report.errors}   Warnings ${cur.report.warnings}   Failed jobs ${cur.report.failedJobs}")
                if (cur.report.failedSteps.isNotEmpty()) Text("Failed steps: ${cur.report.failedSteps}", style = MaterialTheme.typography.bodySmall)
                root?.let { Text("Root cause (${it.certainty.name.lowercase()}): ${it.category.label}", color = Bad); Text("This error blocks APK generation. Later errors may be cascading.", style = MaterialTheme.typography.bodySmall) }
                    ?: Text("Root cause could not be established from the available logs.", style = MaterialTheme.typography.bodySmall)
                cur.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Warn) }
                Row(verticalAlignment = Alignment.CenterVertically) { Switch(byFile, { byFile = it }); Text(" Group by file  "); Switch(warnings, { warnings = it }); Text(" Warnings") }
            }
        }
        val rows: List<Pair<String?, List<Diagnostic>>> = if (byFile) ds.groupBy { it.file ?: "(no file)" }.toList() else listOf(null to ds)
        rows.forEach { (g, list) ->
            if (g != null) item { Title(g) }
            items(list) { d ->
                HubCard(onClick = { pick(d) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(d.category.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Chip(d.severity.name, sevColor(d.severity)); if (d.cascading) { Spacer(Modifier.width(4.dp)); Chip("cascading", Info) }
                    }
                    Mono(d.message.take(220)); if (d.file != null) Mono("${d.file}:${d.line ?: "?"}${d.col?.let { ":$it" } ?: ""}")
                    Text((if (d.count > 1) "x${d.count}  " else "") + d.certainty.name.lowercase() + (if (d.blocksBuild) "  blocks build" else "  does not block build"), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable fun ErrorDetail(vm: MainVm, d: Diagnostic, back: () -> Unit, viewLog: () -> Unit, setTab: (Int) -> Unit) {
    val ctx = LocalContext.current; var confirm by remember { mutableStateOf<Boolean?>(null) }
    val p = vm.patch?.takeIf { vm.patchFor == d }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            TextButton(back) { Text("< Errors") }
            HubCard {
                Title("Summary"); Text(d.category.label, style = MaterialTheme.typography.titleMedium)
                Row { Chip(d.severity.name, sevColor(d.severity)); Spacer(Modifier.width(6.dp)); Chip(if (d.certainty == Certainty.IDENTIFIED) "Definitely identified" else "Suspected", if (d.certainty == Certainty.IDENTIFIED) Ok else Warn) }
                Text("Job: ${d.job}   Step: ${d.step ?: "unknown"}", style = MaterialTheme.typography.bodySmall)
                Text(if (d.blocksBuild) "Prevents APK generation." else "Does not by itself fail the build.", style = MaterialTheme.typography.bodySmall)
            }
            HubCard { Title("Exact message"); Mono(d.message) }
            HubCard { Title("Source location"); Mono(d.file?.let { "$it\nline ${d.line ?: "?"}  column ${d.col ?: "?"}" } ?: "No file reported in the log."); Mono("log line ${d.logLine}") }
            HubCard { Title("Compiler / log output"); d.context.forEach { Mono(it) } }
            HubCard { Title("Likely root cause"); Text(d.category.cause); Title("Recommended fix"); Text(d.category.fix) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(viewLog) { Text("Full log") }
                OutlinedButton({ copyText(ctx, d.message + (d.file?.let { "\n$it:${d.line}" } ?: "")) }) { Text("Copy") }
                if (d.file != null) OutlinedButton({ vm.sel?.let { r -> openUrl(ctx, "https://github.com/${r.fullName}/blob/${vm.branch}/${d.file}" + (d.line?.let { "#L$it" } ?: "")) } }) { Text("Open file") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button({ vm.proposeFix(d) }, enabled = !vm.busy) { Text("Generate fix") }
                OutlinedButton({ vm.workflows.firstOrNull { it.state == "active" }?.let { vm.startBuild(it); setTab(1) } }) { Text("Rebuild project") }
            }
            if (p != null) {
                HubCard {
                    Title("Proposed change: ${p.path}"); Chip("Confidence: ${p.confidence.name}", when (p.confidence) { Confidence.HIGH -> Ok; Confidence.MEDIUM -> Warn; Confidence.LOW -> Bad })
                    Text(p.explanation, style = MaterialTheme.typography.bodySmall); Text("Not guaranteed to fix the build. Review before applying.", style = MaterialTheme.typography.bodySmall, color = Warn)
                    Diff.lines(p.before, p.after).forEach { l -> Mono("${l.kind} ${l.text}", color = when (l.kind) { '+' -> Ok; '-' -> Bad; else -> Color.Unspecified }) }
                    Row { Button({ confirm = false }) { Text("Apply fix") }; Spacer(Modifier.width(8.dp)); OutlinedButton({ confirm = true }) { Text("Apply + rebuild") }; TextButton({ vm.patch = null }) { Text("Reject") } }
                }
            }
        }
    }
    confirm?.let { rb -> p?.let { Confirm("Commit this change?", "This commits ${it.path} to ${vm.branch}. The original is saved locally so you can roll back in Settings.", { vm.applyPatch(it, rb); confirm = null }, { confirm = null }) } }
}

@Composable fun ArtifactsTab(vm: MainVm) {
    val ctx = LocalContext.current
    val run = vm.current?.run ?: vm.runs.firstOrNull { it.conclusion == "success" }
    var saving by remember { mutableStateOf<File?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { u -> u?.let { saving?.let { f -> vm.savePackage(f, it) } } }
    LaunchedEffect(run?.id) { run?.let { if (vm.artifacts.isEmpty()) vm.loadArtifacts(it) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(run?.let { "Artifacts of run #${it.runNumber} (${statusLabel(it.status, it.conclusion)})" } ?: "No finished run selected. Analyze a run first."); run?.let { IconButtonRefresh { vm.loadArtifacts(it) } } }
        if (run != null && vm.artifacts.isEmpty()) item { Text("No artifacts are available for this run.", style = MaterialTheme.typography.bodySmall) }
        items(vm.artifacts) { a ->
            HubCard {
                Text(a.name); Text("${fmtSize(a.sizeBytes)}   expires ${a.expiresAt ?: "?"}${if (a.expired) "  (expired)" else ""}", style = MaterialTheme.typography.bodySmall)
                Button({ vm.fetchPackages(a) }, enabled = !a.expired && !vm.busy) { Text("Download & extract APK/AAB") }
            }
        }
        items(vm.packages) { f ->
            HubCard {
                Text(f.name); Text(fmtSize(f.length()), style = MaterialTheme.typography.bodySmall)
                Row {
                    TextButton({ saving = f; saver.launch(f.name) }) { Text("Save") }; TextButton({ shareFile(ctx, f) }) { Text("Share") }
                    if (f.name.endsWith(".apk")) TextButton({ runCatching { installApk(ctx, f) }.onFailure { vm.say("Install failed: ${it.message}") } }) { Text("Install") }
                }
            }
        }
    }
}

@Composable fun WorkflowsTab(vm: MainVm) {
    var tpl by remember { mutableStateOf(WorkflowTemplate.DEBUG_APK) }
    var jdk by remember { mutableStateOf("17") }; var task by remember { mutableStateOf(tpl.defaultTask) }; var module by remember { mutableStateOf("app") }
    var art by remember { mutableStateOf(tpl.defaultArtifact) }; var file by remember { mutableStateOf("android-build.yml") }; var wrapper by remember { mutableStateOf(true) }
    val wf = vm.wfText
    if (wf != null) {
        var text by remember(wf.first) { mutableStateOf(wf.second) }; var issues by remember { mutableStateOf<List<String>>(emptyList()) }
        Column(Modifier.padding(12.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(wf.first, style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(text, { text = it }, Modifier.weight(1f).fillMaxWidth())
            issues.forEach { Text(it, color = Bad, style = MaterialTheme.typography.bodySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ issues = vm.validateYaml(text); if (issues.isEmpty()) vm.say("Basic syntax checks passed") }) { Text("Validate") }
                Button({ issues = vm.validateYaml(text); if (issues.isEmpty()) vm.commitWorkflow(wf.first, text) }) { Text("Commit") }
                TextButton({ vm.wfText = null }) { Text("Close") }
            }
        }
        return
    }
    val tOpts = TemplateOptions(jdk.toIntOrNull() ?: 17, task, module, art, wrapper, tpl.label)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Title("Workflows in ${vm.sel?.name}") }
        if (vm.workflows.isEmpty()) item { Text("None found.") }
        items(vm.workflows) { w -> HubCard { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(w.name); Mono(w.path + "  " + w.state) }; TextButton({ vm.openWorkflow(w.path) }) { Text("Edit") }; TextButton({ vm.startBuild(w) }) { Text("Run") } } } }
        item {
            HubCard {
                Title("Create from template")
                Picker("Template", tpl.label, WorkflowTemplate.values().map { it.label }, { n -> tpl = WorkflowTemplate.values().first { it.label == n }; task = tpl.defaultTask; art = tpl.defaultArtifact; if (tpl == WorkflowTemplate.AAB) file = "android-aab.yml" })
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { OutlinedTextField(jdk, { jdk = it }, Modifier.weight(1f), label = { Text("JDK") }, singleLine = true); OutlinedTextField(module, { module = it }, Modifier.weight(1f), label = { Text("Module") }, singleLine = true) }
                OutlinedTextField(task, { task = it }, label = { Text("Gradle task") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(art, { art = it }, label = { Text("Artifact path") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(file, { file = it }, label = { Text("File name in .github/workflows") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) { Switch(wrapper, { wrapper = it }); Text(" Use ./gradlew (off = install Gradle in workflow)") }
                Text("Signing values must be stored as repository secrets on GitHub (KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD). This app never writes credentials into YAML.", style = MaterialTheme.typography.bodySmall)
                Mono(tpl.render(tOpts))
                Button({ vm.commitWorkflow(".github/workflows/$file", tpl.render(tOpts)) }, enabled = file.endsWith(".yml") || file.endsWith(".yaml")) { Text("Commit workflow to ${vm.branch}") }
            }
        }
    }
}
