package org.pianojockl.giteahub.ui.profile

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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.pianojockl.giteahub.data.ProfileRepository
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.data.model.UserProfile

@OptIn(ExperimentalCoroutinesApi::class)
class UserProfileViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeProfileRepository : ProfileRepository {
        var profile: Result<UserProfile> = Result.success(
            UserProfile(login = "alice", htmlUrl = "https://example/alice", followers = 5),
        )
        val pages = mutableMapOf<Int, List<RepoCandidate>>()
        val repoRequests = mutableListOf<Int>()
        val favoriteCalls = mutableListOf<String>()
        var favoriteResult: Result<Favorite>? = null

        override suspend fun getUserProfile(accountId: Long, login: String) = profile
        override suspend fun getUserRepositories(accountId: Long, login: String, page: Int): Result<List<RepoCandidate>> {
            repoRequests.add(page)
            return Result.success(pages[page].orEmpty())
        }
        override suspend fun addFavoriteFromRepo(repo: RepoCandidate, accountId: Long?): Result<Favorite> {
            favoriteCalls.add("${repo.owner}/${repo.repo}")
            return favoriteResult ?: Result.failure(IllegalStateException("not configured"))
        }
    }

    @Test
    fun loadsProfileAndPaginatesRepositories() = runTest(dispatcher) {
        val repo = FakeProfileRepository()
        repo.pages[1] = (1..30).map { RepoCandidate("alice", "r$it", "", "", stars = 1) }
        repo.pages[2] = listOf(RepoCandidate("alice", "r31", "", ""))
        val vm = UserProfileViewModel(repo, 1L, "alice")
        advanceUntilIdle()
        assertEquals("alice", vm.state.value.profile?.login)
        assertEquals(30, vm.state.value.repos.size)
        assertTrue(vm.state.value.hasMore)

        vm.loadMore()
        advanceUntilIdle()
        assertEquals(31, vm.state.value.repos.size)
        assertFalse(vm.state.value.hasMore)
        assertEquals(listOf(1, 2), repo.repoRequests)
    }

    @Test
    fun addsFavoriteAndReportsMessage() = runTest(dispatcher) {
        val repo = FakeProfileRepository()
        val candidate = RepoCandidate("alice", "one", "", "")
        repo.favoriteResult = Result.success(
            Favorite(
                id = 1L, kind = ForgeKind.GITHUB,
                serverUrl = "https://github.com", owner = "alice", repo = "one", accountId = 1L,
                description = "", defaultBranch = "main", htmlUrl = "", updatedAt = null,
                lastCommitAt = null, lastCommitSha = null, lastCommitTitle = null,
                lastCommitAuthor = null, fetchedAt = 0L, lastError = null, addedAt = 0L,
            ),
        )
        val vm = UserProfileViewModel(repo, 1L, "alice")
        advanceUntilIdle()
        vm.addFavorite(candidate)
        advanceUntilIdle()
        assertEquals(listOf("alice/one"), repo.favoriteCalls)
        assertEquals("Added alice/one to favorites.", vm.state.value.message)

        vm.dismissMessage()
        assertNull(vm.state.value.message)
    }
}
