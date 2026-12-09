package app.kaaj.android.data

import app.kaaj.android.data.model.CursorPage
import app.kaaj.android.data.model.JobHit

internal fun jobPagingSource(query: JobQuery, search: suspend (JobQuery, String?, Int) -> CursorPage<JobHit>) =
    CursorPagingSource { cursor, size -> search(query, cursor, size) }
