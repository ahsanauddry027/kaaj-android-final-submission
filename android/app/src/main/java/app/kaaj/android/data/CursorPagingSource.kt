package app.kaaj.android.data

import androidx.paging.PagingSource
import androidx.paging.PagingState
import app.kaaj.android.data.model.CursorPage
import app.kaaj.android.data.net.ApiException

internal class CursorPagingSource<T : Any>(
    private val fetch: suspend (String?, Int) -> CursorPage<T>,
) : PagingSource<String, T>() {
    override suspend fun load(params: LoadParams<String>): LoadResult<String, T> = try {
        val page = fetch(params.key, params.loadSize)
        LoadResult.Page(data = page.items, prevKey = null, nextKey = page.nextCursor)
    } catch (error: ApiException) {
        LoadResult.Error(error)
    }

    // The API supplies forward-only cursors. Refresh always starts from the newest results.
    override fun getRefreshKey(state: PagingState<String, T>): String? = null
}
