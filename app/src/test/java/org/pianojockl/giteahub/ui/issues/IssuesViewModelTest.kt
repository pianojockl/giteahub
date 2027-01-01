package org.pianojockl.giteahub.ui.issues

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.pianojockl.giteahub.data.IssuesRepository
import org.pianojockl.giteahub.data.model.IssueComment
import org.pianojockl.giteahub.data.model.IssueDetail
import org.pianojockl.giteahub.data.model.IssueSummary

@OptIn(ExperimentalCoroutinesApi::class)
class IssuesViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun issue(number: Long, state: String = "open") = IssueSummary(
        number = number,
        title = "Issue $number",
        state = state,
        author = "alice",
        updatedAt = 1L,
        htmlUrl = "https://example/$number",
    )

    private class FakeIssuesRepository : IssuesRepository {
        var editable = true
        val pages = mutableMapOf<String, List<IssueSummary>>()
        val requests = mutableListOf<Pair<String, Int>>()
        var createResult: Result<IssueSummary>? = null
        val createCalls = mutableListOf<Pair<String, String>>()
        var detail = IssueDetail(IssueSummary(1, "Issue 1", "open", "alice", 1, ""), "body", 0L, emptyList())
        val commentPages = mutableMapOf<Int, List<IssueComment>>()
        var commentResult: Result<IssueComment>? = null
        var stateResult: Result<Unit> = Result.success(Unit)
        val stateCalls = mutableListOf<Pair<Long, String>>()

        override suspend fun canEdit(favoriteId: Long) = editable
        override suspend fun listIssues(favoriteId: Long, state: String, page: Int): List<IssueSummary> {
            requests.add(state to page)
            return pages["$state|$page"].orEmpty()
        }
        override suspend fun createIssue(favoriteId: Long, title: String, body: String): Result<IssueSummary> {
            createCalls.add(title to body)
            return createResult ?: Result.failure(IllegalStateException("not configured"))
        }
        override suspend fun getIssue(favoriteId: Long, number: Long) = detail
        override suspend fun listIssueComments(favoriteId: Long, number: Long, page: Int) =
            commentPages[page].orEmpty()
        override suspend fun addIssueComment(favoriteId: Long, number: Long, body: String): Result<IssueComment> =
            commentResult ?: Result.failure(IllegalStateException("not configured"))
        override suspend fun setIssueState(favoriteId: Long, number: Long, state: String): Result<Unit> {
            stateCalls.add(number to state)
            return stateResult
        }
    }

    @Test
    fun loadsAndPaginatesIssues() = runTest(dispatcher) {
        val repo = FakeIssuesRepository()
        repo.pages["open|1"] = (1L..30L).map { issue(it) }
        repo.pages["open|2"] = (31L..35L).map { issue(it) }

        val vm = IssuesViewModel(repo, 1L)
        advanceUntilIdle()
        assertEquals(30, vm.state.value.issues.size)
        assertTrue(vm.state.value.hasMore)
        assertTrue(vm.state.value.canWrite)

        vm.loadMore()
        advanceUntilIdle()
        assertEquals(35, vm.state.value.issues.size)
        assertFalse(vm.state.value.hasMore)
        assertEquals(2, vm.state.value.page)
        assertEquals(listOf("open" to 1, "open" to 2), repo.requests)
    }

    @Test
    fun changesFilterAndCreatesIssue() = runTest(dispatcher) {
        val repo = FakeIssuesRepository()
        repo.pages["open|1"] = listOf(issue(1))
        repo.pages["closed|1"] = listOf(issue(2, "closed"))
        repo.createResult = Result.success(issue(99))

        val vm = IssuesViewModel(repo, 1L)
        advanceUntilIdle()
        vm.setFilter("closed")
        advanceUntilIdle()
        assertEquals(listOf(2L), vm.state.value.issues.map { it.number })

        vm.createIssue("New title", "New body")
        advanceUntilIdle()
        assertEquals(listOf("New title" to "New body"), repo.createCalls)
        assertEquals("Created issue #99.", vm.state.value.notice)
        assertFalse(vm.state.value.creating)
        assertEquals("closed" to 1, repo.requests.last())
    }

    @Test
    fun detailPaginatesCommentsAndClosesIssue() = runTest(dispatcher) {
        val repo = FakeIssuesRepository()
        repo.detail = IssueDetail(issue(7), "Details", 123L, listOf("bug"))
        repo.commentPages[1] = (1..50).map { IssueComment("user$it", "comment $it", 0L) }
        repo.commentPages[2] = (51..53).map { IssueComment("user$it", "comment $it", 0L) }
        repo.commentResult = Result.success(IssueComment("me", "hello", 0L))

        val vm = IssueDetailViewModel(repo, 1L, 7L)
        advanceUntilIdle()
        assertEquals(50, vm.state.value.comments.size)
        assertTrue(vm.state.value.commentsHasMore)

        vm.loadMoreComments()
        advanceUntilIdle()
        assertEquals(53, vm.state.value.comments.size)
        assertFalse(vm.state.value.commentsHasMore)

        vm.addComment("hello")
        advanceUntilIdle()
        assertEquals("Comment posted.", vm.state.value.notice)

        vm.setState("closed")
        advanceUntilIdle()
        assertEquals(listOf(7L to "closed"), repo.stateCalls)
        assertEquals("Closed issue #7.", vm.state.value.notice)
    }
}
