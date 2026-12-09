package app.kaaj.android.data

import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import app.kaaj.android.data.model.CursorPage
import app.kaaj.android.data.model.Job
import app.kaaj.android.data.model.JobHit
import app.kaaj.android.data.net.ApiException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JobPagingSourceTest {
    @Test
    fun `append retries the same cursor and filters and stops at the last page`() = runTest {
        val query = JobQuery(text = "driver", monthlyWageMin = 15000)
        val cursors = mutableListOf<String?>()
        val source = jobPagingSource(query) { filters, cursor, size ->
            assertEquals(query, filters)
            assertEquals(20, size)
            cursors += cursor
            when (cursors.size) {
                1 -> CursorPage(listOf(JobHit(Job("first"))), "opaque-cursor")
                2 -> throw ApiException(503)
                else -> CursorPage(listOf(JobHit(Job("last"), saved = true)), null)
            }
        }
        val first = source.load(LoadParams.Refresh(null, 20, false)) as LoadResult.Page
        val next = LoadParams.Append(requireNotNull(first.nextKey), 20, false)
        assertTrue(source.load(next) is LoadResult.Error)
        val last = source.load(next) as LoadResult.Page
        assertEquals(listOf(null, "opaque-cursor", "opaque-cursor"), cursors)
        assertNull(last.nextKey)
        assertTrue(last.data.single().saved)
    }
}
