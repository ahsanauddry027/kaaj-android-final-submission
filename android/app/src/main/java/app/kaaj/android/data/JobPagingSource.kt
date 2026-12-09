package app.kaaj.android.data

import androidx.paging.PagingSource
import androidx.paging.PagingState
import app.kaaj.android.data.model.CursorPage
import app.kaaj.android.data.model.JobHit
import app.kaaj.android.data.net.ApiException

internal class JobPagingSource(
    private val query: JobQuery,
    private val search: suspend (JobQuery, String?, Int) -> CursorPage<JobHit>,
) : PagingSource<String, JobHit>() {
    override suspend fun load(params: LoadParams<String>): LoadResult<String, JobHit> = try {
        val page = search(query, params.key, params.loadSize)
        LoadResult.Page(data = page.items, prevKey = null, nextKey = page.nextCursor)
    } catch (error: ApiException) {
        LoadResult.Error(error)
    }

    // The API provides forward-only cursors. A refresh starts at the newest result for this query.
    override fun getRefreshKey(state: PagingState<String, JobHit>): String? = null
}
