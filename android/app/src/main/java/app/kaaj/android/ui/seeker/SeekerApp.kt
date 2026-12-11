package app.kaaj.android.ui.seeker

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import app.kaaj.android.push.PushTarget
import app.kaaj.android.ui.common.ApplicationNotificationsScreen
import app.kaaj.android.ui.common.LocalAppContainer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.kaaj.android.R
import app.kaaj.android.data.model.Me
import app.kaaj.android.ui.certificates.CertificatesScreen
import app.kaaj.android.ui.nav.CertificatesRoute
import app.kaaj.android.ui.nav.ApplicationRoute
import app.kaaj.android.ui.nav.ApplicationsRoute
import app.kaaj.android.ui.nav.ApplicationUpdatesRoute
import app.kaaj.android.ui.nav.JobsForYouRoute
import app.kaaj.android.ui.nav.SavedRoute
import app.kaaj.android.ui.nav.SearchRoute
import app.kaaj.android.ui.nav.SeekerJobRoute
import app.kaaj.android.ui.nav.SeekerProfileRoute
import app.kaaj.android.ui.nav.VoiceProfileRoute
import app.kaaj.android.ui.voice.VoiceProfileScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import app.kaaj.android.ui.chat.ChatScreen
import app.kaaj.android.ui.nav.ChatRoute
import app.kaaj.android.ui.nav.SettingsRoute
import app.kaaj.android.ui.nav.navigateTab
import app.kaaj.android.ui.settings.SettingsScreen

private class SeekerTab(val route: Any, val label: Int, val icon: ImageVector?, val drawable: Int?, val matches: (NavDestination) -> Boolean)

/** The job seeker's app: Find jobs, Saved, Applications and Profile, with a bottom bar. */
@Composable
fun SeekerApp(me: Me, pending: PushTarget?, consume: () -> Unit) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    val push = LocalAppContainer.current.push
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(me.id) {
        val job = scope.launch { push.refresh() }
        onPauseOrDispose { job.cancel() }
    }
    LaunchedEffect(pending, entry != null) {
        if (pending != null && entry != null) {
            if (pending.seeker == me.id && push.accepts(pending)) {
                nav.navigate(ApplicationRoute(pending.application)) { launchSingleTop = true }
            }
            consume()
        }
    }

    val tabs = listOf(
        SeekerTab(SearchRoute, R.string.nav_find_jobs, Icons.Filled.Search, null) { it.hasRoute<SearchRoute>() },
        SeekerTab(SavedRoute, R.string.nav_saved, Icons.Filled.Star, null) { it.hasRoute<SavedRoute>() },
        SeekerTab(ApplicationsRoute, R.string.nav_applications, null, R.drawable.ic_send) { it.hasRoute<ApplicationsRoute>() },
        SeekerTab(SeekerProfileRoute, R.string.nav_profile, Icons.Filled.AccountCircle, null) { it.hasRoute<SeekerProfileRoute>() },
    )
    val showBar = destination == null || tabs.any { it.matches(destination) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = destination?.hierarchy?.any { tab.matches(it) } == true,
                            onClick = { nav.navigateTab(tab.route) },
                            icon = {
                                if (tab.icon != null) Icon(tab.icon, contentDescription = null)
                                else if (tab.drawable != null) Icon(painterResource(tab.drawable), contentDescription = null)
                            },
                            label = { Text(stringResource(tab.label), maxLines = 1) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = SearchRoute,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable<SearchRoute> {
                SearchScreen(snackbar, onOpenJob = { nav.navigate(SeekerJobRoute(it)) },
                    onJobsForYou = { nav.navigate(JobsForYouRoute) }, onSettings = { nav.navigate(SettingsRoute) })
            }
            composable<JobsForYouRoute> {
                JobsForYouScreen(snackbar, onBack = { nav.popBackStack() },
                    onOpenJob = { nav.navigate(SeekerJobRoute(it)) }, onOpenProfile = { nav.navigate(SeekerProfileRoute) })
            }
            composable<SavedRoute> {
                SavedScreen(snackbar, onOpenJob = { nav.navigate(SeekerJobRoute(it)) })
            }
            composable<ApplicationsRoute> {
                ApplicationsScreen(snackbar, onOpen = { nav.navigate(ApplicationRoute(it)) },
                    onUpdates = { nav.navigate(ApplicationUpdatesRoute) })
            }
            composable<ApplicationUpdatesRoute> {
                ApplicationNotificationsScreen(me.id, onBack = { nav.popBackStack() }, onOpen = { nav.navigate(ApplicationRoute(it)) })
            }
            composable<VoiceProfileRoute> { entry ->
                val container = LocalAppContainer.current
                val searchEntry = remember(entry) { nav.getBackStackEntry<SearchRoute>() }
                val search: SearchViewModel = viewModel(viewModelStoreOwner = searchEntry) {
                    SearchViewModel(container.seeker, container.taxonomy)
                }
                VoiceProfileScreen(onBack = { nav.popBackStack() }, onJobs = {
                    search.useVoice(it)
                    nav.popBackStack(SearchRoute, inclusive = false)
                })
            }
            composable<SeekerProfileRoute> {
                SeekerProfileScreen(snackbar, onNotifications = { nav.navigate(ApplicationUpdatesRoute) },
                    onSettings = { nav.navigate(SettingsRoute) },
                    onCertificates = { nav.navigate(CertificatesRoute) }, onVoice = { nav.navigate(VoiceProfileRoute) })
            }
            composable<CertificatesRoute> {
                CertificatesScreen(reviewer = false, snackbar = snackbar, onBack = { nav.popBackStack() })
            }
            composable<SeekerJobRoute> { backStackEntry ->
                SeekerJobScreen(
                    jobId = backStackEntry.toRoute<SeekerJobRoute>().jobId,
                    snackbar = snackbar,
                    onBack = { nav.popBackStack() },
                    onOpenApplication = { nav.navigate(ApplicationRoute(it)) },
                    onOpenProfile = { nav.navigateTab(SeekerProfileRoute) },
                )
            }
            composable<ChatRoute> { entry ->
                val chat = entry.toRoute<ChatRoute>()
                ChatScreen(chat.applicationId, chat.contact, me, onBack = { nav.popBackStack() })
            }
            composable<ApplicationRoute> { backStackEntry ->
                ApplicationScreen(
                    applicationId = backStackEntry.toRoute<ApplicationRoute>().applicationId,
                    onChat = { id, contact -> nav.navigate(ChatRoute(id, contact)) },
                    snackbar = snackbar,
                    onBack = { nav.popBackStack() },
                    onOpenJob = { nav.navigate(SeekerJobRoute(it)) },
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(me = me, onBack = { nav.popBackStack() })
            }
        }
    }
}
