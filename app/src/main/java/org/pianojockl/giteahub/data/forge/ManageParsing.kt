package org.pianojockl.giteahub.data.forge

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import org.pianojockl.giteahub.data.model.CommitStatus
import org.pianojockl.giteahub.data.model.CommitStatusItem
import org.pianojockl.giteahub.data.model.IssueComment
import org.pianojockl.giteahub.data.model.IssueDetail
import org.pianojockl.giteahub.data.model.IssueSummary
import org.pianojockl.giteahub.data.model.PullRequestDetail
import org.pianojockl.giteahub.data.model.PullRequestSummary
import org.pianojockl.giteahub.data.model.RepositoryDetails

internal fun parseRepositoryDetails(obj: JsonObject): RepositoryDetails {
    val owner = obj.obj("owner")?.str("login") ?: obj.obj("owner")?.str("username").orEmpty()
    return RepositoryDetails(
        owner = owner,
        repo = obj.str("name").orEmpty(),
        description = obj.str("description").orEmpty(),
        htmlUrl = obj.str("html_url").orEmpty(),
        defaultBranch = obj.str("default_branch")?.takeIf { it.isNotBlank() } ?: "main",
        isPrivate = obj.bool("private"),
        isArchived = obj.bool("archived"),
        isFork = obj.bool("fork"),
        isTemplate = obj.bool("template"),
        stars = obj.long("stargazers_count") ?: obj.long("stars_count") ?: 0L,
        forks = obj.long("forks_count") ?: 0L,
        watchers = obj.long("subscribers_count") ?: obj.long("watchers_count") ?: 0L,
        openIssues = obj.long("open_issues_count") ?: 0L,
        topics = obj.arr("topics")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty(),
        language = obj.str("language")?.takeIf { it.isNotBlank() },
        sizeKb = obj.long("size") ?: 0L,
        updatedAt = parseDate(obj.str("pushed_at")) ?: parseDate(obj.str("updated_at")),
        parent = obj.obj("parent")?.str("full_name"),
        canAdmin = obj.obj("permissions")?.bool("admin") ?: false,
        hasIssues = (obj["has_issues"] as? JsonPrimitive)?.booleanOrNull ?: true,
        hasWiki = (obj["has_wiki"] as? JsonPrimitive)?.booleanOrNull ?: true,
        hasPullRequests = (obj["has_pull_requests"] as? JsonPrimitive)?.booleanOrNull ?: true,
    )
}

private fun authorOf(obj: JsonObject): String =
    obj.obj("user")?.str("login") ?: obj.obj("user")?.str("username") ?: obj.str("author") ?: "unknown"

private fun authorAvatarOf(obj: JsonObject): String? =
    obj.obj("user")?.str("avatar_url")?.takeIf { it.isNotBlank() }

internal fun parseIssueSummary(obj: JsonObject, repository: String? = null): IssueSummary =
    IssueSummary(
        number = obj.long("number") ?: 0L,
        title = obj.str("title").orEmpty(),
        state = obj.str("state") ?: "open",
        author = authorOf(obj),
        updatedAt = parseDate(obj.str("updated_at")) ?: parseDate(obj.str("created_at")),
        htmlUrl = obj.str("html_url").orEmpty(),
        isPullRequest = obj.obj("pull_request") != null || obj.bool("pull_request"),
        repository = repository ?: obj.obj("repository")?.str("full_name")
            ?: obj.str("repository_url")?.substringAfter("/repos/", "")?.takeIf { it.isNotBlank() },
        commentCount = (obj.long("comments") ?: 0L).toInt(),
        authorAvatarUrl = authorAvatarOf(obj),
    )

private fun labelsOf(obj: JsonObject): List<String> =
    obj.arr("labels")?.mapNotNull { element ->
        (element as? JsonObject)?.str("name") ?: (element as? JsonPrimitive)?.contentOrNull
    }.orEmpty()

internal fun parseIssueDetail(obj: JsonObject, repository: String? = null): IssueDetail {
    val summary = parseIssueSummary(obj, repository)
    return IssueDetail(
        summary = summary,
        body = obj.str("body").orEmpty(),
        createdAt = parseDate(obj.str("created_at")),
        labels = labelsOf(obj),
    )
}

internal fun parseIssueComment(obj: JsonObject): IssueComment =
    IssueComment(
        author = authorOf(obj),
        body = obj.str("body").orEmpty(),
        createdAt = parseDate(obj.str("created_at")),
        authorAvatarUrl = authorAvatarOf(obj),
    )

private fun prRef(obj: JsonObject, name: String): String =
    obj.obj(name)?.str("ref") ?: obj.str("${name}_branch") ?: ""

internal fun parsePullRequestSummary(obj: JsonObject): PullRequestSummary =
    PullRequestSummary(
        number = obj.long("number") ?: 0L,
        title = obj.str("title").orEmpty(),
        state = obj.str("state") ?: "open",
        author = authorOf(obj),
        createdAt = parseDate(obj.str("created_at")),
        updatedAt = parseDate(obj.str("updated_at")) ?: parseDate(obj.str("created_at")),
        htmlUrl = obj.str("html_url").orEmpty(),
        isDraft = obj.bool("draft"),
        headRef = prRef(obj, "head"),
        baseRef = prRef(obj, "base"),
        authorAvatarUrl = authorAvatarOf(obj),
    )

internal fun parsePullRequestDetail(obj: JsonObject): PullRequestDetail {
    val summary = parsePullRequestSummary(obj)
    val mergeable = (obj["mergeable"] as? JsonPrimitive)?.booleanOrNull
    return PullRequestDetail(
        summary = summary,
        body = obj.str("body").orEmpty(),
        merged = obj.bool("merged"),
        mergeable = mergeable,
        additions = obj.long("additions") ?: 0L,
        deletions = obj.long("deletions") ?: 0L,
        changedFiles = obj.long("changed_files") ?: 0L,
        commitsCount = obj.long("commits") ?: 0L,
        headSha = obj.obj("head")?.str("sha").orEmpty(),
        baseSha = obj.obj("base")?.str("sha").orEmpty(),
    )
}

internal fun parseCommitStatus(obj: JsonObject): CommitStatus {
    val items = obj.arr("statuses")?.mapNotNull { element ->
        val item = element as? JsonObject ?: return@mapNotNull null
        CommitStatusItem(
            context = item.str("context").orEmpty(),
            description = item.str("description").orEmpty(),
            state = item.str("status") ?: item.str("state") ?: "pending",
            targetUrl = item.str("target_url")?.takeIf { it.isNotBlank() },
        )
    }.orEmpty()
    return CommitStatus(
        state = obj.str("state") ?: obj.str("status") ?: "pending",
        statuses = items,
    )
}
