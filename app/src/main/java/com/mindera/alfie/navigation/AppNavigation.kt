package com.mindera.alfie.navigation

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.navigation.plusAssign
import com.google.accompanist.navigation.material.ExperimentalMaterialNavigationApi
import com.google.accompanist.navigation.material.ModalBottomSheetLayout
import com.google.accompanist.navigation.material.rememberBottomSheetNavigator
import com.mindera.alfie.core.deeplink.DeeplinkHandler
import com.mindera.alfie.core.deeplink.DeeplinkResult
import com.mindera.alfie.core.navigation.DirectionProvider
import com.mindera.alfie.core.navigation.Screen
import com.mindera.alfie.core.navigation.arguments.webview.webViewNavArgs
import com.mindera.alfie.designsystem.animation.standard
import com.mindera.alfie.designsystem.component.bottombar.BottomBar
import com.mindera.alfie.designsystem.component.bottombar.BottomBarState
import com.mindera.alfie.designsystem.component.bottombar.rememberBottomBarState
import com.mindera.alfie.designsystem.component.snackbar.SnackbarCustomHost
import com.mindera.alfie.designsystem.component.snackbar.SnackbarCustomHostState
import com.mindera.alfie.designsystem.component.snackbar.SnackbarType
import com.mindera.alfie.designsystem.component.snackbar.rememberSnackbarCustomHostState
import com.mindera.alfie.designsystem.component.topbar.TopBar
import com.mindera.alfie.designsystem.component.topbar.TopBarState
import com.mindera.alfie.designsystem.component.topbar.TopBarTitle
import com.mindera.alfie.designsystem.component.topbar.rememberTopBarState
import com.mindera.alfie.feature.account.expiry.SignInExpiryMessage
import com.mindera.alfie.feature.home.destinations.HomeScreenDestination
import com.mindera.alfie.feature.search.SearchOverlay
import com.mindera.alfie.feature.webview.destinations.WebViewScreenDestination
import com.ramcosta.composedestinations.DestinationsNavHost
import com.ramcosta.composedestinations.animations.defaults.RootNavGraphDefaultAnimations
import com.ramcosta.composedestinations.animations.rememberAnimatedNavHostEngine
import com.ramcosta.composedestinations.navigation.dependency
import com.ramcosta.composedestinations.navigation.navigate
import com.ramcosta.composedestinations.utils.currentDestinationAsState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(
    ExperimentalMaterialNavigationApi::class,
    ExperimentalComposeUiApi::class
)
@Composable
fun AppNavigation(
    startDestination: Screen,
    navGraphs: NavGraphs,
    directionProvider: DirectionProvider,
    deeplinkHandler: DeeplinkHandler
) {
    val navController = rememberNavController()
    val topBarState = rememberTopBarState(isVisible = false)
    val bottomBarState = rememberBottomBarState()
    val snackbarHostState = rememberSnackbarCustomHostState()
    val bottomSheetNavigator = rememberBottomSheetNavigator()
    navController.navigatorProvider += bottomSheetNavigator
    val context = LocalContext.current
    val snackbarScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        // The NavHost sets its graph from inside the Scaffold's content, a subcomposition that can come
        // after this effect starts. DeeplinkHandler holds a result until something collects, so only
        // collect once the graph is set and there is a destination to navigate from.
        navController.currentBackStackEntryFlow.first()
        deeplinkHandler.deeplinkResult.collect { result ->
            when (result) {
                is DeeplinkResult.NavigateTo -> {
                    navController.navigate(
                        direction = result.direction,
                        navOptionsBuilder = result.navOptions
                    )
                }

                is DeeplinkResult.NavigateClearingStack -> {
                    navController.popBackStack(
                        destinationId = navController.graph.findStartDestination().id,
                        inclusive = result.clearStartDestination
                    )
                    navController.navigate(
                        direction = result.direction,
                        navOptionsBuilder = {
                            launchSingleTop = result.launchSingleTop
                            restoreState = result.restoreState
                            popUpTo(navController.graph.findStartDestination().id) {
                                inclusive = result.clearStartDestination
                                saveState = result.saveState
                            }
                        }
                    )
                }

                is DeeplinkResult.Unresolved -> {
                    navController.navigate(
                        direction = WebViewScreenDestination(webViewNavArgs(url = result.url))
                    )
                }

                is DeeplinkResult.ShowError -> {
                    // Launched separately so awaiting the snackbar's display duration does not
                    // block the collector from processing subsequent deeplink results.
                    snackbarScope.launch {
                        snackbarHostState.showSnackbar(
                            type = SnackbarType.Error,
                            message = context.getString(result.messageRes)
                        )
                    }
                }
            }
        }
    }

    // App-wide, so it shows on whatever screen the Shopper is on when their sign-in ends.
    SignInExpiryMessage(
        snackbarHostState = snackbarHostState,
        onSignIn = { navController.navigate(directionProvider.fromScreen(Screen.SignIn)) }
    )

    ModalBottomSheetLayout(
        bottomSheetNavigator = bottomSheetNavigator,
        modifier = Modifier.fillMaxSize()
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets(0.dp),
            topBar = {
                TopBar(
                    state = topBarState,
                    onNavigationClick = { navController.navigateUp() }
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .semantics { testTagsAsResourceId = true }
                .systemBarsPadding()
        ) { padding ->
            (topBarState.title as? TopBarTitle.Search)?.customOverlay?.let { content ->
                content(padding) { innerPadding ->
                    BottomBarScaffold(
                        paddingValues = innerPadding,
                        startDestination = startDestination,
                        navGraphs = navGraphs,
                        topBarState = topBarState,
                        bottomBarState = bottomBarState,
                        snackbarCustomHostState = snackbarHostState,
                        getNavController = { navController },
                        directionProvider = directionProvider
                    )
                }
            } ?: run {
                DefaultOverlayContent(
                    paddingValues = padding,
                    startDestination = startDestination,
                    navGraphs = navGraphs,
                    topBarState = topBarState,
                    bottomBarState = bottomBarState,
                    snackbarCustomHostState = snackbarHostState,
                    getNavController = { navController },
                    directionProvider = directionProvider
                )
            }
        }
    }
}

@Composable
private fun DefaultOverlayContent(
    paddingValues: PaddingValues,
    startDestination: Screen,
    navGraphs: NavGraphs,
    topBarState: TopBarState,
    bottomBarState: BottomBarState,
    snackbarCustomHostState: SnackbarCustomHostState,
    getNavController: () -> NavHostController,
    directionProvider: DirectionProvider
) {
    val isSearchOpen = topBarState.isSearchOpen()
    val searchState = topBarState.getSearchState()

    SearchOverlay(
        isOpen = isSearchOpen,
        onSearchAction = { handler ->
            searchState?.setOnSearchAction(handler)
        },
        onSearchTermChange = { handler ->
            searchState?.setOnSearchTermChange(handler)
        },
        navController = getNavController(),
        directionProvider = directionProvider,
        modifier = Modifier.padding(paddingValues),
        onDismiss = { searchState?.invertSearchOpenState() },
        content = {
            BottomBarScaffold(
                paddingValues = paddingValues,
                startDestination = startDestination,
                navGraphs = navGraphs,
                topBarState = topBarState,
                bottomBarState = bottomBarState,
                snackbarCustomHostState = snackbarCustomHostState,
                getNavController = getNavController,
                directionProvider = directionProvider
            )
        }
    )
}

@Composable
private fun BottomBarScaffold(
    paddingValues: PaddingValues,
    startDestination: Screen,
    navGraphs: NavGraphs,
    topBarState: TopBarState,
    bottomBarState: BottomBarState,
    snackbarCustomHostState: SnackbarCustomHostState,
    getNavController: () -> NavHostController,
    directionProvider: DirectionProvider
) {
    val bottomBarItems = bottomBarItems()
    val navController = getNavController()
    val currentDestination = navController.currentDestinationAsState().value
    bottomBarItems.updateSelectedState(currentDestination)

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        // Hosted here rather than on the outer Scaffold so snackbars stack above the bottom bar:
        // the outer one has no bottomBar slot, so it anchored them to the screen edge, on top of the
        // navigation. With the bar hidden they fall back to the bottom of the screen.
        snackbarHost = { SnackbarCustomHost(snackbarCustomHostState) },
        bottomBar = {
            BottomBar(
                state = bottomBarState,
                items = bottomBarItems,
                onItemClick = { _, item ->
                    (item as? BottomBarDestination)?.let {
                        val keepState = item.shouldRestore(currentDestination)
                        navController.navigate(item.direction) {
                            launchSingleTop = true
                            restoreState = keepState
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = keepState
                            }
                        }
                    }
                }
            )
        },
        modifier = Modifier
            .padding(paddingValues)
            .consumeWindowInsets(paddingValues)
            .systemBarsPadding()
    ) { innerPadding ->
        NavHostContent(
            paddingValues = innerPadding,
            startDestination = startDestination,
            navGraphs = navGraphs,
            topBarState = topBarState,
            bottomBarState = bottomBarState,
            snackbarCustomHostState = snackbarCustomHostState,
            getNavController = getNavController,
            directionProvider = directionProvider
        )
    }
}

@OptIn(ExperimentalMaterialNavigationApi::class, ExperimentalAnimationApi::class)
@Composable
private fun NavHostContent(
    paddingValues: PaddingValues,
    startDestination: Screen,
    navGraphs: NavGraphs,
    topBarState: TopBarState,
    bottomBarState: BottomBarState,
    snackbarCustomHostState: SnackbarCustomHostState,
    getNavController: () -> NavHostController,
    directionProvider: DirectionProvider
) {
    val startDirection = directionProvider.fromScreen(startDestination)
    val startRoute =
        navGraphs.root.destinationsByRoute.getOrDefault(startDirection.route, HomeScreenDestination)

    DestinationsNavHost(
        navGraph = navGraphs.root,
        navController = getNavController(),
        startRoute = startRoute,
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues),
        engine = rememberAnimatedNavHostEngine(
            rootDefaultAnimations = RootNavGraphDefaultAnimations(
                enterTransition = { fadeIn(animationSpec = standard()) },
                exitTransition = { fadeOut(animationSpec = standard()) }
            )
        ),
        dependenciesContainerBuilder = {
            dependency(directionProvider)
            dependency(topBarState)
            dependency(bottomBarState)
            dependency(snackbarCustomHostState)
        }
    )
}
