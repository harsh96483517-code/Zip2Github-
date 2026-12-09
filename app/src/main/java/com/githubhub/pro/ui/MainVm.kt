package com.githubhub.pro.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.githubhub.pro.App
import com.githubhub.pro.data.*
import com.githubhub.pro.data.local.PatchEntity
import com.githubhub.pro.data.local.UploadEntity
import com.githubhub.pro.data.remote.*
import com.githubhub.pro.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipInputStream

data class Acct(val login: String, val avatar: String, val name: String?, val email: String?, val pub: Int, val priv: Int, val scopes: String?, val error: String? = null)

class MainVm(app: Application) : AndroidViewModel(app) {
    private val a = app as App
    val repo get() = a.repo
    val dao get() = a.db.dao()
    val ctx get() = getApplication<App>()
    val toast = MutableSharedFlow<String>(extraBufferCapacity = 8)

    var loggedIn by mutableStateOf(a.tokens.logins().isNotEmpty())
    var active by mutableStateOf(a.tokens.active)
    var accounts by mutableStateOf<List<Acct>>(emptyList())
    var busy by mutableStateOf(false)
    var progress by mutableStateOf<String?>(null)
    private var job: kotlinx.coroutines.Job? = null

    var repos by mutableStateOf<List<Repo>>(emptyList())
    var sel by mutableStateOf<Repo?>(null)
    var branch by mutableStateOf("main")
    var branches by mutableStateOf<List<Branch>>(emptyList())

    fun say(s: String) { toast.tryEmit(s) }
    fun op(block: suspend () -> Unit): kotlinx.coroutines.Job {
        val j = viewModelScope.launch {
            busy = true
            try { block() } catch (e: CancellationException) { progress = null; say("Cancelled"); throw e }
            catch (e: Exception) { say(e.message ?: e.javaClass.simpleName) } finally { busy = false }
        }
        job = j; return j
    }
    fun cancelOp() { job?.cancel(); progress = null }


    // ---- accounts
    fun addAccount(token: String) = op {
        val (u, scopes) = repo.validate(token.trim())
        a.tokens.save(u.login, token.trim()); active = u.login; loggedIn = true
        refreshAccountsInner(); loadReposInner()
        say("Connected as ${u.login}")
    }
    fun refreshAccounts() = op { refreshAccountsInner() }
    private suspend fun refreshAccountsInner() {
        accounts = a.tokens.logins().map { l ->
            try { val (u, sc) = repo.validate(a.tokens.token(l)!!); Acct(l, u.avatarUrl, u.name, u.email, u.publicRepos, u.privateRepos, sc) }
            catch (e: Exception) { Acct(l, "", null, null, 0, 0, null, e.message) }
        }
    }
    fun switchAccount(login: String) = op { a.tokens.active = login; active = login; sel = null; loadReposInner() }
    fun removeAccount(login: String) = op {
        a.tokens.remove(login); active = a.tokens.active; loggedIn = a.tokens.logins().isNotEmpty()
        accounts = accounts.filter { it.login != login }; if (loggedIn) loadReposInner() else repos = emptyList()
    }

    // ---- repos
    fun loadRepos() = op { loadReposInner() }
    private suspend fun loadReposInner() { repos = repo.allRepos() }
    fun createRepo(req: CreateRepoReq, then: (Repo) -> Unit) = op {
        val r = repo.createRepo(req); repos = listOf(r) + repos; selectInner(r); then(r)
    }
    fun select(r: Repo) = op { selectInner(r) }
    private suspend fun selectInner(r: Repo) {
        sel = r; branch = r.defaultBranch; path = ""; items = emptyList(); openFile = null; info = null
        branches = repo.branches(r.owner.login, r.name)
        loadBuildDataInner()
    }
    fun setBranch(b: String) = op { branch = b; loadBuildDataInner(); browseInner(path) }
    fun updateRepo(b: UpdateRepoReq) = op { val r = sel!!; val n = repo.updateRepo(r.owner.login, r.name, b); sel = n; repos = repos.map { if (it.id == n.id) n else it } }
    fun deleteRepo() = op { val r = sel!!; repo.deleteRepo(r.owner.login, r.name); repos = repos.filter { it.id != r.id }; sel = null; say("Repository deleted") }

    // ---- files
    var path by mutableStateOf("")
    var items by mutableStateOf<List<ContentItem>>(emptyList())
    var openFile by mutableStateOf<Triple<String, String, String>?>(null) // path, text, sha
    fun browse(p: String) = op { browseInner(p) }
    private suspend fun browseInner(p: String) { val r = sel ?: return; items = repo.list(r.owner.login, r.name, p, branch); path = p; openFile = null }
    fun open(item: ContentItem) = op {
        val r = sel!!
        if (item.type == "dir") browseInner(item.path) else {
            if (item.size > 1_000_000) throw IllegalStateException("File is larger than 1 MB; download it instead.")
            val (t, sha) = repo.fileText(r.owner.login, r.name, item.path, branch); openFile = Triple(item.path, t, sha)
        }
    }
    fun saveFile(text: String, msg: String) = op {
        val r = sel!!; val f = openFile!!
        repo.putFile(r.owner.login, r.name, f.first, text.toByteArray(), msg, branch, f.third); openFile = null; browseInner(path); say("Committed")
    }
    fun newFile(name: String, text: String) = op {
        val r = sel!!; val p = (if (path.isEmpty()) "" else "$path/") + name
        repo.putFile(r.owner.login, r.name, p, text.toByteArray(), "Create $p", branch, null); browseInner(path)
    }
    fun deleteItem(i: ContentItem) = op { val r = sel!!; repo.deleteFile(r.owner.login, r.name, i.path, i.sha, "Delete ${i.path}", branch); browseInner(path) }
    fun rename(i: ContentItem, newName: String) = op {
        val r = sel!!; val to = i.path.substringBeforeLast('/', "").let { if (it.isEmpty()) newName else "$it/$newName" }
        repo.renameFile(r.owner.login, r.name, i.path, to, branch); browseInner(path)
    }
    fun uploadSingle(uri: Uri) = op {
        val r = sel!!; val name = DocumentFile.fromSingleUri(ctx, uri)?.name ?: "file"
        val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val p = (if (path.isEmpty()) "" else "$path/") + name
        repo.putFile(r.owner.login, r.name, p, bytes, "Upload $p", branch, null); browseInner(path)
    }
    fun downloadFile(i: ContentItem, dest: Uri) = op {
        val r = sel!!; val b = repo.fileBytes(r.owner.login, r.name, i.path, branch)
        ctx.contentResolver.openOutputStream(dest)!!.use { it.write(b) }; say("Saved")
    }
    fun downloadRepoZip(dest: Uri) = op {
        val r = sel!!; progress = "Downloading repository ZIP..."
        ctx.contentResolver.openOutputStream(dest)!!.use { repo.downloadRepoZip(r.owner.login, r.name, branch, it) }; progress = null; say("Repository ZIP saved")
    }
    /** Local snapshot copy of the branch (REST zipball extracted to app storage). */
    var localCopy by mutableStateOf<String?>(null)
    fun cloneSnapshot() = op {
        val r = sel!!; progress = "Downloading snapshot..."
        val tmp = File(ctx.cacheDir, "snap.zip"); tmp.outputStream().use { repo.downloadRepoZip(r.owner.login, r.name, branch, it) }
        val dest = File(ctx.filesDir, "projects/${r.name}").apply { deleteRecursively(); mkdirs() }
        var n = 0
        ZipInputStream(tmp.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val rel = ZipSafety.safePath(e.name)?.substringAfter('/', "") ?: continue
                if (rel.isEmpty() || e.isDirectory) continue
                val f = File(dest, rel); f.parentFile?.mkdirs(); f.outputStream().use { z.copyTo(it) }; n++
            }
        }
        tmp.delete(); progress = null; localCopy = "${dest.absolutePath} ($n files)"
    }

    // ---- git
    var commits by mutableStateOf<List<CommitItem>>(emptyList())
    var commitDetail by mutableStateOf<CommitItem?>(null)
    var compareRes by mutableStateOf<CompareResult?>(null)
    fun loadCommits() = op { val r = sel!!; commits = repo.commits(r.owner.login, r.name, branch) }
    fun showCommit(sha: String) = op { val r = sel!!; commitDetail = repo.commit(r.owner.login, r.name, sha) }
    fun createBranch(name: String) = op { val r = sel!!; repo.createBranch(r.owner.login, r.name, name, branch); branches = repo.branches(r.owner.login, r.name); say("Branch created") }
    fun deleteBranch(name: String) = op { val r = sel!!; repo.deleteBranch(r.owner.login, r.name, name); branches = repo.branches(r.owner.login, r.name) }
    fun compare(base: String, head: String) = op { val r = sel!!; compareRes = repo.compare(r.owner.login, r.name, base, head) }

    // ---- zip / folder upload
    var zipUri by mutableStateOf<Uri?>(null)
    var zipItems by mutableStateOf<List<GitHubRepo.ZipItem>>(emptyList())
    val zipSelected = mutableStateListOf<String>()
    var folderFiles by mutableStateOf<List<Pair<String, Uri>>>(emptyList())
    val folderSelected = mutableStateListOf<String>()
    fun pickZip(uri: Uri) = op {
        zipUri = uri; val l = repo.previewZip(ctx, uri); zipItems = l
        zipSelected.clear(); zipSelected.addAll(l.filter { !it.dir && it.safe && !ZipSafety.isMacJunk(it.path) }.map { it.path })
        val dupes = l.groupBy { it.path }.filter { it.value.size > 1 }.keys
        val bad = l.count { !it.safe }
        if (dupes.isNotEmpty() || bad > 0) say("${dupes.size} duplicate and $bad unsafe entries (unsafe ones are never uploaded)")
    }
    fun pickFolder(uri: Uri) = op {
        val root = DocumentFile.fromTreeUri(ctx, uri) ?: throw IllegalStateException("Cannot open folder")
        val out = ArrayList<Pair<String, Uri>>()
        fun walk(d: DocumentFile, prefix: String) { for (c in d.listFiles()) { val n = c.name ?: continue; if (c.isDirectory) walk(c, "$prefix$n/") else out += ("$prefix$n" to c.uri) } }
        withContext(Dispatchers.IO) { walk(root, "") }
        folderFiles = out; folderSelected.clear(); folderSelected.addAll(out.map { it.first })
    }
    private suspend fun recordUpload(msg: String, sha: String, count: Int) =
        dao.addUpload(UploadEntity(account = active ?: "", repo = sel!!.fullName, branch = branch, commitSha = sha, fileCount = count, message = msg, at = System.currentTimeMillis()))
    fun uploadZip(targetDir: String, msg: String, overwrite: Boolean = true) = op {
        val r = sel ?: throw IllegalStateException("Select a repository first"); val uri = zipUri ?: throw IllegalStateException("Pick a ZIP first")
        val res = repo.uploadZip(ctx, uri, r.owner.login, r.name, branch, targetDir, msg, zipSelected.toSet(), overwrite) { d, t, p -> progress = "Uploading $d/$t  $p" }
        progress = null
        if (res.sha == null) say("Nothing to commit: ${res.summary}") else { recordUpload(msg, res.sha, res.added + res.updated); say("Committed ${res.sha.take(7)}: ${res.summary}") }
    }
    fun uploadFolder(targetDir: String, msg: String, overwrite: Boolean = true) = op {
        val r = sel ?: throw IllegalStateException("Select a repository first")
        val c = repo.Committer(r.owner.login, r.name, branch, overwrite); c.loadExisting(); val prefix = targetDir.trim('/').let { if (it.isEmpty()) "" else "$it/" }
        val chosen = folderFiles.filter { it.first in folderSelected }; var d = 0
        for ((p, u) in chosen) {
            val bytes = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(u)!!.use { it.readBytes() } }
            c.addFile(prefix + p, bytes); d++; progress = "Uploading $d/${chosen.size}  $p"
        }
        val res = c.result(c.commit(msg)); progress = null
        if (res.sha == null) say("Nothing to commit: ${res.summary}") else { recordUpload(msg, res.sha, res.added + res.updated); say("Committed ${res.sha.take(7)}: ${res.summary}") }
    }

    // ---- builds
    var workflows by mutableStateOf<List<Workflow>>(emptyList())
    var runs by mutableStateOf<List<Run>>(emptyList())
    var current by mutableStateOf<RunAnalysis?>(null)
    var artifacts by mutableStateOf<List<Artifact>>(emptyList())
    var packages by mutableStateOf<List<File>>(emptyList())
    fun loadBuildData() = op { loadBuildDataInner() }
    private suspend fun loadBuildDataInner() {
        val r = sel ?: return
        workflows = repo.workflows(r.owner.login, r.name); runs = repo.runs(r.owner.login, r.name, branch)
    }
    fun startBuild(wf: Workflow) = op {
        val r = sel!!; repo.dispatch(r.owner.login, r.name, wf.id, branch); say("Build requested on $branch")
        delay(4000); loadBuildDataInner()
        runs.firstOrNull { it.status != "completed" }?.let { RunWatchWorker.schedule(ctx, r.owner.login, r.name, it.id) }
    }
    fun cancelRun(run: Run) = op { val r = sel!!; repo.cancel(r.owner.login, r.name, run.id); delay(1500); loadBuildDataInner() }
    fun rerun(run: Run, failedOnly: Boolean) = op {
        val r = sel!!; if (failedOnly) repo.rerunFailed(r.owner.login, r.name, run.id) else repo.rerun(r.owner.login, r.name, run.id)
        delay(2000); loadBuildDataInner(); RunWatchWorker.schedule(ctx, r.owner.login, r.name, run.id)
    }
    fun analyze(run: Run) = op {
        val r = sel!!; progress = "Downloading and analysing logs..."
        current = a.build.analyze(r.owner.login, r.name, run); progress = null
        artifacts = if (run.status == "completed") repo.artifacts(r.owner.login, r.name, run.id) else emptyList()
    }
    fun loadArtifacts(run: Run) = op { val r = sel!!; artifacts = repo.artifacts(r.owner.login, r.name, run.id); packages = emptyList() }
    fun fetchPackages(art: Artifact) = op {
        val r = sel!!; progress = "Downloading artifact..."
        val z = repo.downloadArtifact(r.owner.login, r.name, art.id); packages = repo.extractPackages(z); progress = null
        if (packages.isEmpty()) say("Artifact contains no APK/AAB files")
    }
    fun savePackage(f: File, dest: Uri) = op { withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(dest)!!.use { o -> f.inputStream().use { it.copyTo(o) } } }; say("Saved") }
    fun exportReport(rep: com.githubhub.pro.data.local.ReportEntity, dest: Uri, pdf: Boolean) = op {
        withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(dest)!!.use { o: OutputStream -> if (pdf) a.build.exportPdf(rep, o) else a.build.exportText(rep, o) } }; say("Report exported")
    }
    fun compareReports(x: com.githubhub.pro.data.local.ReportEntity, y: com.githubhub.pro.data.local.ReportEntity) = a.build.compare(x, y)
    fun runDuration(r: Run) = a.build.durationSec(r)
    fun clearHistory() = op { dao.clearReports(); dao.clearUploads(); dao.clearPatches() }

    // ---- inspector
    var info by mutableStateOf<ProjectInfo?>(null)
    fun inspect() = op {
        val r = sel ?: throw IllegalStateException("Select a repository"); val tree = repo.treePaths(r.owner.login, r.name, branch)
        val texts = HashMap<String, String>()
        for (p in Inspector.keyFiles) if (p in tree) runCatching { texts[p] = repo.fileText(r.owner.login, r.name, p, branch).first }
        info = Inspector.inspect(tree, texts)
    }

    // ---- fix assistant
    var patch by mutableStateOf<Patch?>(null)
    var patchFor by mutableStateOf<Diagnostic?>(null)
    fun proposeFix(d: Diagnostic) = op {
        val r = sel!!; patchFor = d; patch = null
        val wf = workflows.map { it.path }
        val files = HashMap<String, String>()
        for (p in FixEngine.filesNeeded(d, wf)) runCatching { files[p] = repo.fileText(r.owner.login, r.name, p, branch).first }
        patch = FixEngine.propose(d, files)
        if (patch == null) say("No safe automatic fix for this error. Use the recommended fix text and edit manually.")
    }
    fun applyPatch(p: Patch, rebuild: Boolean) = op {
        val r = sel!!
        val cur = runCatching { repo.fileText(r.owner.login, r.name, p.path, branch) }.getOrNull()
        if ((cur?.first ?: "") != p.before) throw IllegalStateException("${p.path} changed since the diff was generated. Re-generate the fix.")
        repo.putFile(r.owner.login, r.name, p.path, p.after.toByteArray(), "Fix: ${p.explanation.take(60)} (Hub Pro, user approved)", branch, cur?.second)
        dao.addPatch(PatchEntity(repo = r.fullName, branch = branch, path = p.path, before = p.before, after = p.after, explanation = p.explanation, commitSha = null, at = System.currentTimeMillis()))
        patch = null; say("Committed fix to $branch")
        if (rebuild) workflows.firstOrNull { it.state == "active" }?.let { repo.dispatch(r.owner.login, r.name, it.id, branch); delay(4000); loadBuildDataInner() }
    }
    fun rollback(p: PatchEntity) = op {
        val r = sel ?: throw IllegalStateException("Open the repository first"); if (r.fullName != p.repo) throw IllegalStateException("Open ${p.repo} to roll back")
        val cur = repo.fileText(r.owner.login, r.name, p.path, p.branch)
        if (p.before.isEmpty()) repo.deleteFile(r.owner.login, r.name, p.path, cur.second, "Rollback ${p.path}", p.branch)
        else repo.putFile(r.owner.login, r.name, p.path, p.before.toByteArray(), "Rollback ${p.path}", p.branch, cur.second)
        dao.markRolledBack(p.id); say("Rolled back")
    }

    // ---- workflow editor
    var wfText by mutableStateOf<Triple<String, String, String?>?>(null) // path, text, sha
    fun openWorkflow(path: String) = op { val r = sel!!; val (t, s) = repo.fileText(r.owner.login, r.name, path, branch); wfText = Triple(path, t, s) }
    fun commitWorkflow(path: String, text: String) = op {
        val r = sel!!; val sha = runCatching { repo.fileText(r.owner.login, r.name, path, branch).second }.getOrNull()
        repo.putFile(r.owner.login, r.name, path, text.toByteArray(), "Update $path", branch, sha); wfText = null; loadBuildDataInner(); say("Workflow committed")
    }
    fun validateYaml(t: String): List<String> = buildList {
        if (t.contains('\t')) add("Tabs are not allowed in YAML indentation.")
        if (!Regex("(?m)^on:|^\"on\":|^true:").containsMatchIn(t)) add("Missing top-level 'on:' trigger.")
        if (!Regex("(?m)^jobs:").containsMatchIn(t)) add("Missing top-level 'jobs:'.")
        if (t.count { it == '"' } % 2 != 0) add("Unbalanced double quotes.")
        if (Regex("(?i)(password|token)\\s*:\\s*['\"]?[^\\s$'\"{][^\\s]{5,}").containsMatchIn(t)) add("Possible hardcoded credential. Use GitHub Secrets.")
    }

    init { if (loggedIn) { refreshAccounts(); loadRepos() } }
}
