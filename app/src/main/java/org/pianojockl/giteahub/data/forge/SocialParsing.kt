package org.pianojockl.giteahub.data.forge

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.pianojockl.giteahub.data.model.NotificationItem
import org.pianojockl.giteahub.data.model.UserProfile

internal fun parseGitHubNotification(element: JsonElement): NotificationItem? {
    val obj = element as? JsonObject ?: return null
    val id = obj.str("id") ?: return null
    val subject = obj.obj("subject")
    val repository = obj.obj("repository")
    val fullName = repository?.str("full_name")
    val repoHtml = repository?.str("html_url").orEmpty()
    val subjectApiUrl = subject?.str("url").orEmpty()
    val htmlUrl = when {
        repoHtml.isBlank() -> subject?.str("html_url") ?: subjectApiUrl
        subjectApiUrl.contains("/repos/$fullName") -> {
            val suffix = subjectApiUrl.substringAfter("/repos/$fullName")
            val webSuffix = when {
                suffix.startsWith("/pulls/") -> suffix.replaceFirst("/pulls/", "/pull/")
                suffix.startsWith("/commits/") -> suffix.replaceFirst("/commits/", "/commit/")
                else -> suffix
            }
            repoHtml.trimEnd('/') + webSuffix
        }
        else -> repoHtml
    }
    return NotificationItem(
        id = id,
        title = subject?.str("title").orEmpty().ifBlank { "Notification" },
        type = subject?.str("type").orEmpty().ifBlank { "Repository" },
        repository = fullName,
        htmlUrl = htmlUrl,
        unread = obj.bool("unread"),
        updatedAt = parseDate(obj.str("updated_at")),
        reason = obj.str("reason")?.takeIf { it.isNotBlank() },
    )
}

internal fun parseGiteaNotification(element: JsonElement): NotificationItem? {
    val obj = element as? JsonObject ?: return null
    val id = obj.str("id") ?: obj.long("id")?.toString() ?: return null
    val subject = obj.obj("subject")
    val repository = obj.obj("repository")
    val repoHtml = repository?.str("html_url").orEmpty()
    val subjectHtml = subject?.str("html_url").orEmpty()
    return NotificationItem(
        id = id,
        title = subject?.str("title").orEmpty().ifBlank { "Notification" },
        type = subject?.str("type").orEmpty().ifBlank { "Repository" },
        repository = repository?.str("full_name"),
        htmlUrl = subjectHtml.ifBlank { repoHtml },
        unread = obj.bool("unread"),
        updatedAt = parseDate(obj.str("updated_at")),
        reason = subject?.str("state")?.takeIf { it.isNotBlank() },
    )
}

internal fun parseGitHubUserProfile(obj: JsonObject): UserProfile {
    val login = obj.str("login") ?: obj.str("username") ?: ""
    val type = obj.str("type").orEmpty()
    return UserProfile(
        login = login,
        displayName = obj.str("name")?.takeIf { it.isNotBlank() },
        avatarUrl = obj.str("avatar_url")?.takeIf { it.isNotBlank() },
        htmlUrl = obj.str("html_url").orEmpty(),
        bio = obj.str("bio")?.takeIf { it.isNotBlank() },
        location = obj.str("location")?.takeIf { it.isNotBlank() },
        company = obj.str("company")?.takeIf { it.isNotBlank() },
        blog = obj.str("blog")?.takeIf { it.isNotBlank() },
        followers = obj.long("followers") ?: 0L,
        following = obj.long("following") ?: 0L,
        publicRepos = obj.long("public_repos") ?: 0L,
        isOrganization = type.equals("Organization", ignoreCase = true),
    )
}

internal fun parseGiteaUserProfile(obj: JsonObject, organization: Boolean = false): UserProfile {
    val login = obj.str("login") ?: obj.str("username") ?: obj.str("name") ?: ""
    return UserProfile(
        login = login,
        displayName = obj.str("full_name")?.takeIf { it.isNotBlank() },
        avatarUrl = obj.str("avatar_url")?.takeIf { it.isNotBlank() },
        htmlUrl = obj.str("html_url").orEmpty(),
        bio = obj.str("description")?.takeIf { it.isNotBlank() },
        location = obj.str("location")?.takeIf { it.isNotBlank() },
        company = null,
        blog = obj.str("website")?.takeIf { it.isNotBlank() },
        followers = obj.long("followers_count") ?: 0L,
        following = obj.long("following_count") ?: 0L,
        publicRepos = obj.long("public_repos") ?: 0L,
        isOrganization = organization,
    )
}
