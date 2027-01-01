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
}
