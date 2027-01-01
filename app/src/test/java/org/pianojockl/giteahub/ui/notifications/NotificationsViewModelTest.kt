package org.pianojockl.giteahub.ui.notifications

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.pianojockl.giteahub.data.NotificationsRepository
import org.pianojockl.giteahub.data.model.Account
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.NotificationItem

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun item(id: String, unread: Boolean = true) = NotificationItem(
        id = id,
        title = "Title $id",
        type = "Issue",
        repository = "o/r",
        htmlUrl = "https://example/$id",
        unread = unread,
        updatedAt = 1L,
    )

    private class FakeNotificationsRepository : NotificationsRepository {
        var items: Result<List<NotificationItem>> = Result.success(emptyList())
        val marked = mutableListOf<String>()
        var markAllCalls = 0
        var markError: Throwable? = null

        override suspend fun listNotifications(accountId: Long) = items
        override suspend fun markNotificationRead(accountId: Long, threadId: String): Result<Unit> {
            marked.add(threadId)
            return markError?.let { Result.failure(it) } ?: Result.success(Unit)
        }
        override suspend fun markAllNotificationsRead(accountId: Long): Result<Unit> {
            markAllCalls++
            return markError?.let { Result.failure(it) } ?: Result.success(Unit)
        }
    }

    @Test
    fun loadsMarksReadAndMarksAllRead() = runTest(dispatcher) {
        val repo = FakeNotificationsRepository()
        repo.items = Result.success(listOf(item("1"), item("2")))
        val accounts = MutableStateFlow(
            listOf(Account(1L, ForgeKind.GITHUB, "https://github.com", "me", hasToken = true)),
        )
        val favorites = MutableStateFlow<List<Favorite>>(emptyList())
        val vm = NotificationsViewModel(repo, accounts, favorites)
        advanceUntilIdle()
        assertEquals(1, vm.accounts.value.size)

        vm.load(1L)
        advanceUntilIdle()
        assertEquals(2, vm.state.value.items.size)
        assertFalse(vm.state.value.loading)

        vm.markRead(1L, vm.state.value.items.first())
        advanceUntilIdle()
        assertEquals(listOf("1"), repo.marked)
        assertFalse(vm.state.value.items.first().unread)
        assertTrue(vm.state.value.items[1].unread)

        vm.markAllRead(1L)
        advanceUntilIdle()
        assertEquals(1, repo.markAllCalls)
        assertTrue(vm.state.value.items.none { it.unread })
        assertEquals("All notifications marked read.", vm.state.value.message)
    }

    @Test
    fun reportsLoadAndMarkErrors() = runTest(dispatcher) {
        val repo = FakeNotificationsRepository()
        repo.items = Result.failure(IllegalStateException("offline"))
        val vm = NotificationsViewModel(repo, MutableStateFlow(emptyList()), MutableStateFlow(emptyList()))
        vm.load(1L)
        advanceUntilIdle()
        assertNotNull(vm.state.value.error)

        repo.items = Result.success(listOf(item("1")))
        vm.load(1L)
        advanceUntilIdle()
        repo.markError = IllegalStateException("read only token")
        vm.markRead(1L, vm.state.value.items.first())
        advanceUntilIdle()
        assertTrue(vm.state.value.items.first().unread)
        assertNotNull(vm.state.value.message)
        vm.dismissMessage()
        assertNull(vm.state.value.message)
    }
}
