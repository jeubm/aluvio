package com.nuvio.tv.data.remote.api

import com.nuvio.tv.data.remote.dto.GitHubReleaseDto
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Headers

/** Aluvio's own release feed, in GitHub's release format. Written by `tools/publicar-tv.sh`. */
interface GitHubReleaseApi {

    @Headers("Cache-Control: no-cache")
    @GET("releases/tv-latest.json")
    suspend fun getLatestRelease(): Response<GitHubReleaseDto>

    @Headers("Cache-Control: no-cache")
    @GET("releases/tv-all.json")
    suspend fun getReleases(): Response<List<GitHubReleaseDto>>
}
