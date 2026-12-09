@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.kaaj.android.ui.seeker

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import app.kaaj.android.R
import app.kaaj.android.data.JobQuery
import app.kaaj.android.data.jobPagingSource
import app.kaaj.android.data.SeekerRepository
import app.kaaj.android.data.TaxonomyRepository
import app.kaaj.android.data.model.JobHit
import app.kaaj.android.data.model.JobType
import app.kaaj.android.data.model.SearchSort
import app.kaaj.android.data.model.Shift
import app.kaaj.android.data.model.Term
import app.kaaj.android.data.model.VoiceProfile
import app.kaaj.android.data.net.ApiException
import app.kaaj.android.domain.Format
import app.kaaj.android.domain.WholeNumber
import app.kaaj.android.ui.common.ChoiceChips
import app.kaaj.android.ui.common.ErrorState
import app.kaaj.android.ui.common.FormField
import app.kaaj.android.ui.common.KaajTopBar
import app.kaaj.android.ui.common.KaajViewModel
import app.kaaj.android.ui.common.LoadingBox
import app.kaaj.android.ui.common.LocalAppContainer
import app.kaaj.android.ui.common.MessageEffect
import app.kaaj.android.ui.common.SectionCard
import app.kaaj.android.ui.common.SingleTermPicker
import app.kaaj.android.ui.common.TermSearch
import app.kaaj.android.ui.common.isBangla
import app.kaaj.android.ui.common.label
import app.kaaj.android.ui.common.lastKnownLocation
import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

/** Job search (M2-1, wireframe S03/S04): keyword, filters, sort, and the saved star on each result. */
class SearchViewModel(private val seeker: SeekerRepository, taxonomy: TaxonomyRepository) : KaajViewModel() {
    var query by mutableStateOf(JobQuery())
        private set
    var category by mutableStateOf<Term?>(null)
        private set
    var wageText by mutableStateOf("")
        private set
    var nearMe by mutableStateOf(false)
        private set
    private val submittedQuery = MutableStateFlow(query)
    @OptIn(ExperimentalCoroutinesApi::class)
    val results = submittedQuery.flatMapLatest { filters ->
        Pager(PagingConfig(pageSize = 20, initialLoadSize = 20, prefetchDistance = 5, enablePlaceholders = false)) {
            jobPagingSource(filters, seeker::search)
        }.flow
    }.cachedIn(viewModelScope)
    private val savedOverrides = mutableStateMapOf<String, Boolean>()
    private val changingSaved = mutableSetOf<String>()
    /** The job seeker's home from their profile (for "near my area"), loaded once. */
    private var home: Pair<Double, Double>? = null
    private var opened = false

    val categories = TermSearch(viewModelScope) { taxonomy.occupations(it) }
    private var pending: Job? = null

    fun open(refresh: () -> Unit) {
        if (opened) refresh()
        opened = true
        viewModelScope.launch {
            try {
                val profile = seeker.profile()
                val lat = profile?.homeLatitude
                val lng = profile?.homeLongitude
                home = if (lat != null && lng != null) lat to lng else null
            } catch (_: ApiException) {
                // The phone's own location is still available when the profile cannot be loaded.
            }
        }
    }

    private fun submitQuery(delayMillis: Long = 0) {
        pending?.cancel()
        if (delayMillis == 0L) {
            submittedQuery.value = query
            return
        }
        pending = viewModelScope.launch {
            delay(delayMillis)
            submittedQuery.value = query
        }
    }

    fun type(text: String) {
        query = query.copy(text = text)
        submitQuery(delayMillis = 400)
    }

    fun chooseCategory(term: Term?) {
        category = term
        query = query.copy(occupationId = term?.id)
        submitQuery()
    }

    fun setType(type: JobType?) { query = query.copy(type = type); submitQuery() }

    fun setShift(shift: Shift?) { query = query.copy(shift = shift); submitQuery() }

    fun setSort(sort: SearchSort) { query = query.copy(sort = sort); submitQuery() }

    fun setRadius(km: Double) { query = query.copy(radiusKm = km); submitQuery() }

    fun setWage(text: String) {
        wageText = text
        query = query.copy(monthlyWageMin = (WholeNumber.parse(text) as? WholeNumber.Value)?.number?.toInt())
        submitQuery(500)
    }

    /** True when there is a point to search around (profile home or [phoneLocation]). */
    fun useNearMe(on: Boolean, phoneLocation: Pair<Double, Double>? = null): Boolean {
        val point = phoneLocation ?: home
        if (on && point == null) return false
        nearMe = on
        query = if (on && point != null) {
            query.copy(latitude = point.first, longitude = point.second, radiusKm = query.radiusKm ?: 10.0, sort = SearchSort.NEAREST)
        } else {
            query.copy(latitude = null, longitude = null, sort = if (query.sort == SearchSort.NEAREST) SearchSort.NEWEST else query.sort)
        }
        submitQuery()
        return true
    }

    fun clearFilters() {
        category = null
        wageText = ""
        nearMe = false
        categories.clear()
        query = JobQuery(text = query.text)
        submitQuery()
    }

    fun useVoice(profile: VoiceProfile) {
        category = profile.occupation
        categories.clear()
        wageText = profile.monthlyMinimum?.toString().orEmpty()
        nearMe = false
        query = JobQuery(occupationId = category?.id, shift = profile.shift, monthlyWageMin = profile.monthlyMinimum)
        submitQuery()
    }

    fun clearSavedOverrides() = savedOverrides.clear()

    fun isSaved(hit: JobHit): Boolean = savedOverrides[hit.job.id] ?: hit.saved

    fun toggleSave(hit: JobHit) {
        if (!changingSaved.add(hit.job.id)) return
        val save = !isSaved(hit)
        viewModelScope.launch {
            try {
                seeker.setSaved(hit.job.id, save)
                savedOverrides[hit.job.id] = save
                say(if (save) R.string.job_saved_done else R.string.job_unsaved_done)
            } catch (e: ApiException) {
                say(e)
            } finally {
                changingSaved.remove(hit.job.id)
            }
        }
    }
}

@Composable
fun SearchScreen(snackbar: SnackbarHostState, onOpenJob: (String) -> Unit, onJobsForYou: () -> Unit, onSettings: () -> Unit) {
    val container = LocalAppContainer.current
    val vm: SearchViewModel = viewModel { SearchViewModel(container.seeker, container.taxonomy) }
    val context = LocalContext.current
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var noLocation by rememberSaveable { mutableStateOf(false) }
    MessageEffect(vm.messages, snackbar)
    val results = vm.results.collectAsLazyPagingItems()
    fun refresh() {
        vm.clearSavedOverrides()
        results.refresh()
    }
    LaunchedEffect(vm) { vm.open(::refresh) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val here = if (granted.values.any { it }) lastKnownLocation(context) else null
        noLocation = !vm.useNearMe(true, here?.let { it.latitude to it.longitude })
    }

    Scaffold(
        topBar = {
            KaajTopBar(title = stringResource(R.string.nav_find_jobs), actions = {
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.nav_settings)) }
            })
        },
    ) { padding ->
        val refreshState = results.loadState.refresh
        val appendState = results.loadState.append
        PullToRefreshBox(
            isRefreshing = refreshState is LoadState.Loading && results.itemCount > 0,
            onRefresh = ::refresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item {
                    FilledTonalButton(onClick = onJobsForYou, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.jobs_for_you))
                    }
                }
                item {
                    OutlinedTextField(
                        value = vm.query.text,
                        onValueChange = vm::type,
                        placeholder = { Text(stringResource(R.string.search_placeholder)) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.search_near_me), modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                            Switch(checked = vm.nearMe, onCheckedChange = { on ->
                                if (!on) {
                                    vm.useNearMe(false)
                                } else if (!vm.useNearMe(true)) {
                                    permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                }
                            })
                        }
                        Text(
                            stringResource(if (noLocation && !vm.nearMe) R.string.search_no_location else R.string.search_near_me_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (noLocation && !vm.nearMe) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    Column {
                        TextButton(onClick = { showFilters = !showFilters }) {
                            Icon(if (showFilters) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
                            Text(stringResource(R.string.search_filters))
                        }
                        if (showFilters) Filters(vm)
                    }
                }
                if (refreshState is LoadState.Error) {
                    item { ErrorState(refreshState.error as ApiException, onRetry = results::retry) }
                }
                when {
                    refreshState is LoadState.Loading && results.itemCount == 0 -> item { LoadingBox() }
                    results.itemCount == 0 && refreshState is LoadState.NotLoading -> item {
                        Text(stringResource(R.string.search_empty), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp))
                    }
                    results.itemCount > 0 -> {
                        items(results.itemCount, key = results.itemKey { it.job.id }) { index ->
                            val hit = results[index] ?: return@items
                            SeekerJobCard(hit.copy(saved = vm.isSaved(hit)), onClick = { onOpenJob(hit.job.id) },
                                onToggleSave = { vm.toggleSave(hit) })
                        }
                        when (appendState) {
                            is LoadState.Loading -> item { LoadingBox() }
                            is LoadState.Error -> item { ErrorState(appendState.error as ApiException, onRetry = results::retry) }
                            else -> Unit
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun Filters(vm: SearchViewModel) {
    val bangla = isBangla()
    SectionCard {
        SingleTermPicker(
            search = vm.categories,
            selected = vm.category,
            label = stringResource(R.string.job_category),
            placeholder = stringResource(R.string.job_category_placeholder),
            onSelect = vm::chooseCategory,
        )
        if (vm.nearMe) {
            Text(stringResource(R.string.search_radius, Format.localDigits((vm.query.radiusKm ?: 10.0).toInt(), bangla)), style = MaterialTheme.typography.labelLarge)
            ChoiceChips(
                options = listOf(3.0, 5.0, 10.0, 20.0, 50.0),
                selected = vm.query.radiusKm,
                label = { Format.localDigits(it.toInt(), bangla) + " km" },
                onSelect = vm::setRadius,
            )
        }
        Text(stringResource(R.string.job_job_type), style = MaterialTheme.typography.labelLarge)
        ChoiceChips(
            options = listOf<JobType?>(null) + JobType.entries,
            selected = vm.query.type,
            label = { it?.label() ?: stringResource(R.string.search_any_type) },
            onSelect = vm::setType,
        )
        Text(stringResource(R.string.job_shift_label), style = MaterialTheme.typography.labelLarge)
        ChoiceChips(
            options = listOf<Shift?>(null) + Shift.entries,
            selected = vm.query.shift,
            label = { it?.label() ?: stringResource(R.string.search_any_shift) },
            onSelect = vm::setShift,
        )
        FormField(
            value = vm.wageText,
            onValueChange = vm::setWage,
            label = stringResource(R.string.search_wage_min),
            keyboardType = KeyboardType.Number,
        )
        Text(stringResource(R.string.search_sort), style = MaterialTheme.typography.labelLarge)
        ChoiceChips(
            options = if (vm.nearMe) SearchSort.entries else listOf(SearchSort.NEWEST, SearchSort.WAGE),
            selected = vm.query.sort,
            label = {
                stringResource(
                    when (it) {
                        SearchSort.NEWEST -> R.string.search_sort_newest
                        SearchSort.NEAREST -> R.string.search_sort_nearest
                        SearchSort.WAGE -> R.string.search_sort_wage
                    },
                )
            },
            onSelect = vm::setSort,
        )
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            TextButton(onClick = vm::clearFilters) { Text(stringResource(R.string.search_clear)) }
        }
    }
}
