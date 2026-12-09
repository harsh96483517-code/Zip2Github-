package com.githubhub.pro.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable data class User(
    val login: String, val id: Long = 0,
    @SerialName("avatar_url") val avatarUrl: String = "",
    val name: String? = null, val email: String? = null,
    @SerialName("public_repos") val publicRepos: Int = 0,
    @SerialName("total_private_repos") val privateRepos: Int = 0,
)
@Serializable data class Owner(val login: String)
@Serializable data class Repo(
    val id: Long, val name: String,
    @SerialName("full_name") val fullName: String,
    @SerialName("private") val isPrivate: Boolean = false, val description: String? = null,
    @SerialName("default_branch") val defaultBranch: String = "main",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("clone_url") val cloneUrl: String = "",
    val archived: Boolean = false,
    @SerialName("updated_at") val updatedAt: String = "",
    val owner: Owner,
)
@Serializable data class CreateRepoReq(
    val name: String, val description: String = "", @SerialName("private") val isPrivate: Boolean = true,
    @SerialName("auto_init") val autoInit: Boolean = true,
    @SerialName("gitignore_template") val gitignore: String? = null,
    @SerialName("license_template") val license: String? = null,
)
@Serializable data class UpdateRepoReq(
    val description: String? = null, @SerialName("private") val isPrivate: Boolean? = null, val archived: Boolean? = null,
    @SerialName("default_branch") val defaultBranch: String? = null,
)
@Serializable data class Branch(val name: String, val commit: BranchCommit, @SerialName("protected") val isProtected: Boolean = false)
@Serializable data class BranchCommit(val sha: String)
@Serializable data class ContentItem(
    val name: String, val path: String, val sha: String, val size: Long = 0, val type: String,
    val content: String? = null, val encoding: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null,
)
@Serializable data class PutContentReq(val message: String, val content: String, val sha: String? = null, val branch: String? = null)
@Serializable data class DeleteContentReq(val message: String, val sha: String, val branch: String? = null)
@Serializable data class BlobReq(val content: String, val encoding: String = "base64")
@Serializable data class Sha(val sha: String)
@Serializable data class TreeEntry(val path: String, val mode: String = "100644", val type: String = "blob", val sha: String? = null)
@Serializable data class TreeReq(@SerialName("base_tree") val baseTree: String? = null, val tree: List<TreeEntry>)
@Serializable data class CommitReq(val message: String, val tree: String, val parents: List<String>)
@Serializable data class RefObj(val sha: String)
@Serializable data class Ref(val ref: String = "", @SerialName("object") val obj: RefObj)
@Serializable data class CreateRefReq(val ref: String, val sha: String)
@Serializable data class UpdateRefReq(val sha: String, val force: Boolean = false)
@Serializable data class GitCommitDetail(val message: String = "", val author: GitPerson? = null, val tree: Sha? = null)
@Serializable data class GitPerson(val name: String = "", val date: String = "")
@Serializable data class CommitItem(
    val sha: String, val commit: GitCommitDetail,
    @SerialName("html_url") val htmlUrl: String = "",
    val files: List<ChangedFile> = emptyList(),
)
@Serializable data class ChangedFile(val filename: String, val status: String = "", val additions: Int = 0, val deletions: Int = 0, val patch: String? = null)
@Serializable data class CompareResult(
    val status: String = "", @SerialName("ahead_by") val aheadBy: Int = 0, @SerialName("behind_by") val behindBy: Int = 0,
    @SerialName("total_commits") val totalCommits: Int = 0, val files: List<ChangedFile> = emptyList(),
)
@Serializable data class TreeResp(val tree: List<TreeNode> = emptyList(), val truncated: Boolean = false)
@Serializable data class TreeNode(val path: String, val type: String, val sha: String = "", val size: Long = 0)

@Serializable data class WorkflowsResp(val workflows: List<Workflow> = emptyList())
@Serializable data class Workflow(val id: Long, val name: String, val path: String, val state: String = "")
@Serializable data class RunsResp(@SerialName("workflow_runs") val runs: List<Run> = emptyList())
@Serializable data class Run(
    val id: Long, val name: String? = null,
    @SerialName("run_number") val runNumber: Int = 0,
    val status: String? = null, val conclusion: String? = null,
    @SerialName("head_branch") val headBranch: String? = null,
    @SerialName("head_sha") val headSha: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("run_started_at") val startedAt: String? = null,
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("workflow_id") val workflowId: Long = 0,
    val event: String = "",
)
@Serializable data class JobsResp(val jobs: List<Job> = emptyList())
@Serializable data class Job(
    val id: Long, val name: String, val status: String? = null, val conclusion: String? = null,
    @SerialName("started_at") val startedAt: String? = null, @SerialName("completed_at") val completedAt: String? = null,
    val steps: List<Step> = emptyList(),
)
@Serializable data class Step(val name: String, val status: String? = null, val conclusion: String? = null, val number: Int = 0)
@Serializable data class ArtifactsResp(val artifacts: List<Artifact> = emptyList())
@Serializable data class Artifact(
    val id: Long, val name: String,
    @SerialName("size_in_bytes") val sizeBytes: Long = 0, val expired: Boolean = false,
    @SerialName("expires_at") val expiresAt: String? = null,
)
@Serializable data class DispatchReq(val ref: String, val inputs: Map<String, String> = emptyMap())
@Serializable data class ApiError(val message: String = "")
