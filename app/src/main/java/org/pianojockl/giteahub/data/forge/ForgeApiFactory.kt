package org.pianojockl.giteahub.data.forge

import okhttp3.OkHttpClient
import org.pianojockl.giteahub.data.model.ForgeKind
import java.util.concurrent.TimeUnit

/** Builds stateless API clients. Credentials are only passed to their own forge. */
class ForgeApiFactory(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
) {
    fun create(kind: ForgeKind, serverUrl: String, token: String?): ForgeApi = when (kind) {
        ForgeKind.GITHUB -> GitHubApi(client, token)
        ForgeKind.GITEA -> GiteaApi(client, serverUrl, token)
    }
}
