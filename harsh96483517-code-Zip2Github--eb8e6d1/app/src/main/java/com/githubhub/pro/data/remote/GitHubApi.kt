package com.githubhub.pro.data.remote

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

interface GitHubApi {
    @GET("user") suspend fun user(): Response<User>
    @GET("user/repos") suspend fun repos(
        @Query("per_page") perPage: Int = 100, @Query("page") page: Int = 1,
        @Query("sort") sort: String = "updated", @Query("affiliation") aff: String = "owner,collaborator",
    ): Response<List<Repo>>
    @POST("user/repos") suspend fun createRepo(@Body b: CreateRepoReq): Response<Repo>
    @GET("repos/{o}/{r}") suspend fun repo(@Path("o") o: String, @Path("r") r: String): Response<Repo>
    @PATCH("repos/{o}/{r}") suspend fun updateRepo(@Path("o") o: String, @Path("r") r: String, @Body b: UpdateRepoReq): Response<Repo>
    @DELETE("repos/{o}/{r}") suspend fun deleteRepo(@Path("o") o: String, @Path("r") r: String): Response<Unit>
    @Streaming @GET("repos/{o}/{r}/zipball/{ref}") suspend fun zipball(@Path("o") o: String, @Path("r") r: String, @Path("ref", encoded = true) ref: String): Response<ResponseBody>

    @GET("repos/{o}/{r}/branches") suspend fun branches(@Path("o") o: String, @Path("r") r: String, @Query("per_page") pp: Int = 100): Response<List<Branch>>
    @GET("repos/{o}/{r}/commits") suspend fun commits(@Path("o") o: String, @Path("r") r: String, @Query("sha") sha: String?, @Query("per_page") pp: Int = 30, @Query("page") page: Int = 1): Response<List<CommitItem>>
    @GET("repos/{o}/{r}/commits/{sha}") suspend fun commit(@Path("o") o: String, @Path("r") r: String, @Path("sha") sha: String): Response<CommitItem>
    @GET("repos/{o}/{r}/compare/{spec}") suspend fun compare(@Path("o") o: String, @Path("r") r: String, @Path("spec", encoded = true) spec: String): Response<CompareResult>

    @GET("repos/{o}/{r}/contents/{path}") suspend fun contents(@Path("o") o: String, @Path("r") r: String, @Path("path", encoded = true) path: String, @Query("ref") ref: String?): Response<List<ContentItem>>
    @GET("repos/{o}/{r}/contents/{path}") suspend fun file(@Path("o") o: String, @Path("r") r: String, @Path("path", encoded = true) path: String, @Query("ref") ref: String?): Response<ContentItem>
    @PUT("repos/{o}/{r}/contents/{path}") suspend fun putFile(@Path("o") o: String, @Path("r") r: String, @Path("path", encoded = true) path: String, @Body b: PutContentReq): Response<ResponseBody>
    @HTTP(method = "DELETE", path = "repos/{o}/{r}/contents/{path}", hasBody = true)
    suspend fun deleteFile(@Path("o") o: String, @Path("r") r: String, @Path("path", encoded = true) path: String, @Body b: DeleteContentReq): Response<ResponseBody>

    @POST("repos/{o}/{r}/git/blobs") suspend fun blob(@Path("o") o: String, @Path("r") r: String, @Body b: BlobReq): Response<Sha>
    @POST("repos/{o}/{r}/git/trees") suspend fun tree(@Path("o") o: String, @Path("r") r: String, @Body b: TreeReq): Response<Sha>
    @GET("repos/{o}/{r}/git/trees/{sha}") suspend fun getTree(@Path("o") o: String, @Path("r") r: String, @Path("sha", encoded = true) sha: String, @Query("recursive") rec: Int = 1): Response<TreeResp>
    @POST("repos/{o}/{r}/git/commits") suspend fun gitCommit(@Path("o") o: String, @Path("r") r: String, @Body b: CommitReq): Response<Sha>
    @GET("repos/{o}/{r}/git/commits/{sha}") suspend fun getGitCommit(@Path("o") o: String, @Path("r") r: String, @Path("sha") sha: String): Response<GitCommitDetail>
    @GET("repos/{o}/{r}/git/ref/heads/{branch}") suspend fun ref(@Path("o") o: String, @Path("r") r: String, @Path("branch", encoded = true) b: String): Response<Ref>
    @PATCH("repos/{o}/{r}/git/refs/heads/{branch}") suspend fun updateRef(@Path("o") o: String, @Path("r") r: String, @Path("branch", encoded = true) b: String, @Body body: UpdateRefReq): Response<Ref>
    @POST("repos/{o}/{r}/git/refs") suspend fun createRef(@Path("o") o: String, @Path("r") r: String, @Body b: CreateRefReq): Response<Ref>
    @DELETE("repos/{o}/{r}/git/refs/heads/{branch}") suspend fun deleteRef(@Path("o") o: String, @Path("r") r: String, @Path("branch", encoded = true) b: String): Response<Unit>

    @GET("repos/{o}/{r}/actions/workflows") suspend fun workflows(@Path("o") o: String, @Path("r") r: String): Response<WorkflowsResp>
    @POST("repos/{o}/{r}/actions/workflows/{id}/dispatches") suspend fun dispatch(@Path("o") o: String, @Path("r") r: String, @Path("id") id: Long, @Body b: DispatchReq): Response<ResponseBody>
    @GET("repos/{o}/{r}/actions/runs") suspend fun runs(@Path("o") o: String, @Path("r") r: String, @Query("branch") branch: String?, @Query("per_page") pp: Int = 30, @Query("page") page: Int = 1): Response<RunsResp>
    @GET("repos/{o}/{r}/actions/runs/{id}") suspend fun run(@Path("o") o: String, @Path("r") r: String, @Path("id") id: Long): Response<Run>
    @GET("repos/{o}/{r}/actions/runs/{id}/jobs") suspend fun jobs(@Path("o") o: String, @Path("r") r: String, @Path("id") id: Long, @Query("per_page") pp: Int = 100): Response<JobsResp>
    @Streaming @GET("repos/{o}/{r}/actions/jobs/{id}/logs") suspend fun jobLog(@Path("o") o: String, @Path("r") r: String, @Path("id") id: Long): Response<ResponseBody>
    @POST("repos/{o}/{r}/actions/runs/{id}/cancel") suspend fun cancel(@Path("o") o: String, @Path("r") r: String, @Path("id") id: Long): Response<ResponseBody>
    @POST("repos/{o}/{r}/actions/runs/{id}/rerun") suspend fun rerun(@Path("o") o: String, @Path("r") r: String, @Path("id") id: Long): Response<ResponseBody>
    @POST("repos/{o}/{r}/actions/runs/{id}/rerun-failed-jobs") suspend fun rerunFailed(@Path("o") o: String, @Path("r") r: String, @Path("id") id: Long): Response<ResponseBody>
    @GET("repos/{o}/{r}/actions/runs/{id}/artifacts") suspend fun artifacts(@Path("o") o: String, @Path("r") r: String, @Path("id") id: Long): Response<ArtifactsResp>
    @Streaming @GET("repos/{o}/{r}/actions/artifacts/{id}/zip") suspend fun artifactZip(@Path("o") o: String, @Path("r") r: String, @Path("id") id: Long): Response<ResponseBody>
    @PUT("repos/{o}/{r}/actions/secrets/{name}") suspend fun putSecret(@Path("o") o: String, @Path("r") r: String, @Path("name") name: String, @Body b: Map<String, String>): Response<ResponseBody>
    @GET("repos/{o}/{r}/actions/secrets") suspend fun secrets(@Path("o") o: String, @Path("r") r: String): Response<ResponseBody>
}
