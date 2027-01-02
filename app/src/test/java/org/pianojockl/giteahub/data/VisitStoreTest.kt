package org.pianojockl.giteahub.data

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VisitStoreTest {

    @Test
    fun recordsVisitsAndPersistsAcrossInstances() {
        val context: Context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("giteahub_visits", Context.MODE_PRIVATE).edit().clear().commit()

        val store = VisitStore(context)
        store.record(7L)
        store.record(7L)
        assertEquals(2, store.visits.value[7L]?.count)
        assertTrue((store.visits.value[7L]?.lastVisitedAt ?: 0L) > 0L)

        val reloaded = VisitStore(context)
        assertEquals(2, reloaded.visits.value[7L]?.count)
    }

    @Test
    fun refStoreRemembersAndClearsPerFavorite() {
        val context: Context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("giteahub_refs", Context.MODE_PRIVATE).edit().clear().commit()
        val store = RefStore(context)
        assertEquals(null, store.refFor(1L))
        store.setRef(1L, "feature/test")
        store.setRef(2L, "v2.0")
        assertEquals("feature/test", RefStore(context).refFor(1L))
        assertEquals("v2.0", store.refFor(2L))
        store.clear(1L)
        assertEquals(null, store.refFor(1L))
        assertEquals("v2.0", store.refFor(2L))
    }
}
