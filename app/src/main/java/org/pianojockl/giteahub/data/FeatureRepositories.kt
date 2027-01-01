package org.pianojockl.giteahub.data

import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.IssueComment
import org.pianojockl.giteahub.data.model.IssueDetail
import org.pianojockl.giteahub.data.model.IssueSummary
import org.pianojockl.giteahub.data.model.NotificationItem
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.data.model.UserProfile

/** Narrow gateway used by issue ViewModels; makes them testable with fakes. */
interface IssuesRepository {
    suspend fun canEdit(favoriteId: Long): Boolean
    suspend fun listIssues(favoriteId: Long, state: String, page: Int = 1): List<IssueSummary>
    suspend fun createIssue(favoriteId: Long, title: String, body: String): Result<IssueSummary>
    suspend fun getIssue(favoriteId: Long, number: Long): IssueDetail
    suspend fun listIssueComments(favoriteId: Long, number: Long, page: Int = 1): List<IssueComment>
    suspend fun addIssueComment(favoriteId: Long, number: Long, body: String): Result<IssueComment>
    suspend fun setIssueState(favoriteId: Long, number: Long, state: String): Result<Unit>
}

interface NotificationsRepository {
    suspend fun listNotifications(accountId: Long): Result<List<NotificationItem>>
    suspend fun markNotificationRead(accountId: Long, threadId: String): Result<Unit>
    suspend fun markAllNotificationsRead(accountId: Long): Result<Unit>
}

interface ProfileRepository {
    suspend fun getUserProfile(accountId: Long, login: String): Result<UserProfile>
    suspend fun getUserRepositories(accountId: Long, login: String, page: Int = 1): Result<List<RepoCandidate>>
    suspend fun addFavoriteFromRepo(repo: RepoCandidate, accountId: Long?): Result<Favorite>
}
