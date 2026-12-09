package com.githubhub.pro.data

import android.content.Context
import android.util.Base64
import com.githubhub.pro.core.TokenStore
import com.githubhub.pro.data.remote.*
import com.githubhub.pro.domain.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.*
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

data class UploadResult(val sha: String?, val added: Int, val updated: Int, val unchanged: Int, val skipped: Int) {
    val summary get() = "$added new, $updated updated, $unchanged unchanged" + if (skipped > 0) ", $skipped skipped (already exist)" else ""
}

class ApiException(val code: Int, message: String) : IOException(message)

val HubJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

class GitHubRepo(private val ctx: Context, private val tokens: TokenStore) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val b = chain.request().newBuilder()
                .header("Accept", "application/vnd.github+json").header("X-GitHub-Api-Version", "2022-11-28")
            tokens.activeToken()?.let { b.header("Authorization", "Bearer $it") }
            chain.proceed(b.build())
        }.build()
    val api: GitHubApi = Retrofit.Builder().baseUrl("https://api.github.com/").client(client)
        .addConverterFactory(HubJson.asConverterFactory("application/json".toMediaType())).build().create(GitHubApi::class.java)

    /** Validate a token without storing it: uses a one-off client. Returns user + X-OAuth-Scopes header. */
    suspend fun validate(token: String): Pair<User, String?> = withContext(Dispatchers.IO) {
        val c = client.newBuilder().apply { interceptors().clear() }
            .addInterceptor { it.proceed(it.request().newBuilder().header("Accept", "application/vnd.github+json").header("Authorization", "Bearer $token").build()) }.build()
        val a = Retrofit.Builder().baseUrl("https://api.github.com/").client(c)
            .addConverterFactory(HubJson.asConverterFactory("application/json".toMediaType())).build().create(GitHubApi::class.java)
        val r = a.user()
        if (!r.isSuccessful) throw ApiException(r.code(), explain(r.code(), errText(r), "user"))
        r.body()!! to r.headers()["X-OAuth-Scopes"]
    }

    fun errText(r: Response<*>): String = runCatching {
        HubJson.decodeFromString<ApiError>(r.errorBody()?.string().orEmpty()).message
    }.getOrDefault("")

    fun explain(code: Int, msg: String, what: String): String = when (code) {
        401 -> "Token invalid or expired (401). Create a new token and add it again."
        403 -> "Forbidden (403): $msg. The token likely lacks permission for '$what' (classic: repo/workflow scope; fine-grained: Contents, Actions, Administration as needed) or rate limit was hit."
        404 -> "Not found (404) for '$what'. The resource does not exist or the token cannot see it (private repos need 'repo' / Contents access)."
        409 -> "Conflict (409): $msg"
        422 -> "Rejected by GitHub (422): $msg"
        else -> "GitHub error $code: $msg"
    }

    /** Unwrap a response or throw an explanatory exception. */
    fun <T> ok(r: Response<T>, what: String): T {
        if (!r.isSuccessful) throw ApiException(r.code(), explain(r.code(), errText(r), what))
        @Suppress("UNCHECKED_CAST") return (r.body() ?: Unit) as T
    }
    private fun okEmpty(r: Response<*>, what: String) { if (!r.isSuccessful) throw ApiException(r.code(), explain(r.code(), errText(r), what)) }

    suspend fun <T> retry(times: Int = 3, block: suspend () -> T): T {
        var delayMs = 800L; var last: Throwable? = null
        repeat(times) {
            try { return block() } catch (e: CancellationException) { throw e }
            catch (e: ApiException) { if (e.code in 400..499 && e.code != 429) throw e; last = e }
            catch (e: IOException) { last = e }
            delay(delayMs); delayMs *= 2
        }
        throw last ?: IOException("failed")
    }

    // ---- repos
    suspend fun allRepos(): List<Repo> = withContext(Dispatchers.IO) {
        val out = ArrayList<Repo>(); var page = 1
        while (true) { val l = ok(api.repos(100, page), "repositories"); out += l; if (l.size < 100) break; page++ }
        out
    }
    suspend fun createRepo(req: CreateRepoReq): Repo = withContext(Dispatchers.IO) {
        val r = api.createRepo(req)
        if (r.code() == 422 && errText(r).contains("already exists", true)) throw ApiException(422, "A repository named '${req.name}' already exists on this account.")
        ok(r, "create repository")
    }
    suspend fun updateRepo(o: String, r: String, b: UpdateRepoReq) = withContext(Dispatchers.IO) { ok(api.updateRepo(o, r, b), "update repository") }
    suspend fun deleteRepo(o: String, r: String) = withContext(Dispatchers.IO) { okEmpty(api.deleteRepo(o, r), "delete repository (needs delete_repo scope)") }

    // ---- contents
    suspend fun list(o: String, r: String, path: String, ref: String?): List<ContentItem> = withContext(Dispatchers.IO) {
        ok(api.contents(o, r, enc(path), ref), "contents").sortedWith(compareBy({ it.type != "dir" }, { it.name.lowercase() }))
    }
    suspend fun fileText(o: String, r: String, path: String, ref: String?): Pair<String, String> = withContext(Dispatchers.IO) {
        val f = ok(api.file(o, r, enc(path), ref), path)
        val raw = Base64.decode((f.content ?: "").replace("\n", ""), Base64.DEFAULT)
        String(raw, Charsets.UTF_8) to f.sha
    }
    suspend fun fileBytes(o: String, r: String, path: String, ref: String?): ByteArray = withContext(Dispatchers.IO) {
        Base64.decode((ok(api.file(o, r, enc(path), ref), path).content ?: "").replace("\n", ""), Base64.DEFAULT)
    }
    suspend fun putFile(o: String, r: String, path: String, bytes: ByteArray, msg: String, branch: String, sha: String?) = withContext(Dispatchers.IO) {
        okEmpty(api.putFile(o, r, enc(path), PutContentReq(msg, Base64.encodeToString(bytes, Base64.NO_WRAP), sha, branch)), "write $path")
    }
    suspend fun deleteFile(o: String, r: String, path: String, sha: String, msg: String, branch: String) = withContext(Dispatchers.IO) {
        okEmpty(api.deleteFile(o, r, enc(path), DeleteContentReq(msg, sha, branch)), "delete $path")
    }
    suspend fun renameFile(o: String, r: String, from: String, to: String, branch: String) = withContext(Dispatchers.IO) {
        val bytes = fileBytes(o, r, from, branch)
        val sha = ok(api.file(o, r, enc(from), branch), from).sha
        putFile(o, r, to, bytes, "Rename $from to $to", branch, null)
        deleteFile(o, r, from, sha, "Remove $from (renamed to $to)", branch)
    }
    private fun enc(p: String) = p.trim('/').split('/').joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    // ---- branches / commits
    suspend fun branches(o: String, r: String) = withContext(Dispatchers.IO) { ok(api.branches(o, r), "branches") }
    suspend fun createBranch(o: String, r: String, name: String, from: String) = withContext(Dispatchers.IO) {
        val sha = ok(api.ref(o, r, from), "branch $from").obj.sha
        ok(api.createRef(o, r, CreateRefReq("refs/heads/$name", sha)), "create branch")
    }
    suspend fun deleteBranch(o: String, r: String, name: String) = withContext(Dispatchers.IO) { okEmpty(api.deleteRef(o, r, name), "delete branch") }
    suspend fun commits(o: String, r: String, branch: String?, page: Int = 1) = withContext(Dispatchers.IO) { ok(api.commits(o, r, branch, 30, page), "commits") }
    suspend fun commit(o: String, r: String, sha: String) = withContext(Dispatchers.IO) { ok(api.commit(o, r, sha), "commit") }
    suspend fun compare(o: String, r: String, base: String, head: String) = withContext(Dispatchers.IO) { ok(api.compare(o, r, "$base...$head"), "compare") }

    // ---- git data upload
    inner class Committer(val o: String, val r: String, val branch: String, val overwrite: Boolean = true) {
        private val entries = ArrayList<com.githubhub.pro.data.remote.TreeEntry>()
        private var existing: Map<String, String> = emptyMap()
        var added = 0; var updated = 0; var unchanged = 0; var skipped = 0
        val count get() = entries.size
        /** Loads path -> blob sha of the branch so existing files can be replaced (or skipped if identical). */
        suspend fun loadExisting() = withContext(Dispatchers.IO) {
            existing = runCatching {
                val t = api.getTree(o, r, branch)
                val b = t.body()
                if (t.isSuccessful && b != null && !b.truncated) b.tree.filter { it.type == "blob" }.associate { it.path to it.sha } else emptyMap()
            }.getOrDefault(emptyMap())
        }
        fun result(sha: String?) = UploadResult(sha, added, updated, unchanged, skipped)
        suspend fun addFile(path: String, bytes: ByteArray) {
            val old = existing[path]
            if (old != null) {
                if (!overwrite) { skipped++; return }
                if (old == GitHash.blobSha(bytes)) { unchanged++; return }
                updated++
            } else added++
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val sha = retry { ok(api.blob(o, r, BlobReq(b64)), "create blob").sha }
            entries += com.githubhub.pro.data.remote.TreeEntry(path, "100644", "blob", sha)
        }
        /** Creates tree(s) on top of the current branch tree (existing files are kept), commits, moves the branch ref. */
        suspend fun commit(message: String): String? = withContext(Dispatchers.IO) {
            if (entries.isEmpty()) return@withContext null
            var parent = currentHead(o, r, branch)
            var base = retry { ok(api.getGitCommit(o, r, parent), "parent commit").tree?.sha }
            for (chunk in entries.chunked(300)) base = retry { ok(api.tree(o, r, TreeReq(base, chunk)), "create tree").sha }
            val c = retry { ok(api.gitCommit(o, r, CommitReq(message, base!!, listOf(parent))), "create commit").sha }
            retry { ok(api.updateRef(o, r, branch, UpdateRefReq(c)), "update branch '$branch'") }
            c
        }
    }
    private suspend fun currentHead(o: String, r: String, branch: String): String {
        val first = api.ref(o, r, branch)
        if (first.isSuccessful) return first.body()!!.obj.sha
        if (first.code() == 404 || first.code() == 409) {
            // Empty repository (or missing branch): bootstrap with a placeholder file so Git Data API works.
            val repo = ok(api.repo(o, r), "repository")
            if (branch == repo.defaultBranch) {
                putFile(o, r, ".gitkeep", ByteArray(0), "Initialize repository", branch, null)
                return ok(api.ref(o, r, branch), "branch $branch").obj.sha
            }
        }
        throw ApiException(first.code(), "Branch '$branch' not found. Create it first in the Git manager.")
    }

    // ---- zip / folder helpers
    data class ZipItem(val path: String, val size: Long, val dir: Boolean, val safe: Boolean)

    suspend fun previewZip(ctx: Context, uri: android.net.Uri): List<ZipItem> = withContext(Dispatchers.IO) {
        val out = ArrayList<ZipItem>()
        ctx.contentResolver.openInputStream(uri)!!.buffered().use { ins ->
            ZipInputStream(ins).use { z ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val e = z.nextEntry ?: break
                    val safe = ZipSafety.safePath(e.name)
                    var n = 0L
                    if (!e.isDirectory) { while (true) { val k = z.read(buf); if (k < 0) break; n += k } }
                    out += ZipItem(safe ?: e.name, n, e.isDirectory, safe != null)
                }
            }
        }
        out
    }

    suspend fun uploadZip(ctx: Context, uri: android.net.Uri, o: String, r: String, branch: String, targetDir: String, msg: String,
                          selected: Set<String>, overwrite: Boolean, onProgress: (Int, Int, String) -> Unit): UploadResult = withContext(Dispatchers.IO) {
        val committer = Committer(o, r, branch, overwrite)
        committer.loadExisting()
        val total = selected.size; var done = 0
        val prefix = targetDir.trim('/').let { if (it.isEmpty()) "" else "$it/" }
        ctx.contentResolver.openInputStream(uri)!!.buffered().use { ins ->
            ZipInputStream(ins).use { z ->
                while (true) {
                    ensureActive()
                    val e = z.nextEntry ?: break
                    if (e.isDirectory) continue
                    val p = ZipSafety.safePath(e.name) ?: continue
                    if (p !in selected) continue
                    val bos = ByteArrayOutputStream()
                    z.copyTo(bos)
                    if (bos.size() > 90 * 1024 * 1024) throw IOException("$p is larger than GitHub's 100 MB file limit")
                    committer.addFile(prefix + p, bos.toByteArray())
                    done++; onProgress(done, total, p)
                }
            }
        }
        val sha = committer.commit(msg)
        committer.result(sha)
    }

    // ---- actions
    suspend fun workflows(o: String, r: String) = withContext(Dispatchers.IO) { ok(api.workflows(o, r), "workflows").workflows }
    suspend fun runs(o: String, r: String, branch: String?) = withContext(Dispatchers.IO) { ok(api.runs(o, r, branch), "workflow runs").runs }
    suspend fun jobs(o: String, r: String, id: Long) = withContext(Dispatchers.IO) { ok(api.jobs(o, r, id), "jobs").jobs }
    suspend fun artifacts(o: String, r: String, id: Long) = withContext(Dispatchers.IO) { ok(api.artifacts(o, r, id), "artifacts").artifacts }
    suspend fun dispatch(o: String, r: String, wf: Long, ref: String) = withContext(Dispatchers.IO) {
        okEmpty(api.dispatch(o, r, wf, DispatchReq(ref)), "start workflow (needs Actions: write; workflow must have workflow_dispatch trigger)")
    }
    suspend fun cancel(o: String, r: String, id: Long) = withContext(Dispatchers.IO) { okEmpty(api.cancel(o, r, id), "cancel run") }
    suspend fun rerun(o: String, r: String, id: Long) = withContext(Dispatchers.IO) { okEmpty(api.rerun(o, r, id), "rerun") }
    suspend fun rerunFailed(o: String, r: String, id: Long) = withContext(Dispatchers.IO) { okEmpty(api.rerunFailed(o, r, id), "rerun failed jobs") }

    /** Streams a job log into a cache file. Returns null if GitHub has no log (not started, expired or deleted). */
    suspend fun downloadJobLog(o: String, r: String, jobId: Long): File? = withContext(Dispatchers.IO) {
        val resp = api.jobLog(o, r, jobId)
        if (resp.code() == 404 || resp.code() == 410) return@withContext null
        if (!resp.isSuccessful) throw ApiException(resp.code(), explain(resp.code(), errText(resp), "job logs"))
        val f = File(ctx.cacheDir, "log_${r}_$jobId.txt")
        resp.body()!!.use { b -> b.byteStream().use { i -> f.outputStream().use { i.copyTo(it) } } }
        f
    }
    suspend fun downloadArtifact(o: String, r: String, id: Long): File = withContext(Dispatchers.IO) {
        val resp = api.artifactZip(o, r, id)
        if (!resp.isSuccessful) throw ApiException(resp.code(), explain(resp.code(), errText(resp), "artifact download (410 = expired)"))
        val f = File(ctx.cacheDir, "artifact_$id.zip")
        resp.body()!!.use { b -> b.byteStream().use { i -> f.outputStream().use { i.copyTo(it) } } }
        f
    }
    suspend fun downloadRepoZip(o: String, r: String, ref: String, dest: OutputStream) = withContext(Dispatchers.IO) {
        val resp = api.zipball(o, r, ref)
        if (!resp.isSuccessful) throw ApiException(resp.code(), explain(resp.code(), errText(resp), "repository zip"))
        resp.body()!!.use { b -> b.byteStream().use { it.copyTo(dest) } }
    }
    /** Extracts .apk/.aab entries from an artifact zip into cache. */
    suspend fun extractPackages(zip: File): List<File> = withContext(Dispatchers.IO) {
        val out = ArrayList<File>(); val dir = File(ctx.cacheDir, "pkgs").apply { mkdirs() }
        ZipInputStream(zip.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val safe = ZipSafety.safePath(e.name) ?: continue
                if (e.isDirectory || !(safe.endsWith(".apk") || safe.endsWith(".aab"))) continue
                val f = File(dir, safe.substringAfterLast('/'))
                f.outputStream().use { z.copyTo(it) }; out += f
            }
        }
        out
    }

    // ---- project tree
    suspend fun treePaths(o: String, r: String, branch: String): List<String> = withContext(Dispatchers.IO) {
        ok(api.getTree(o, r, branch), "repository tree").tree.filter { it.type == "blob" }.map { it.path }
    }
}
