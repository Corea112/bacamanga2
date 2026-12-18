package com.bacamanga

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.bacamanga.auth.AuthViewModel
import com.bacamanga.auth.EmailVerificationScreen
import com.bacamanga.auth.LoginScreen
import com.bacamanga.auth.RegisterScreen
import com.bacamanga.core.DisplayRefreshRateHelper
import com.bacamanga.domain.model.AuthState
import com.bacamanga.domain.model.ComicCategory
import com.bacamanga.domain.model.PendingReadTarget
import com.bacamanga.domain.model.SortOption
import com.bacamanga.domain.model.ThemeMode
import com.bacamanga.navigation.AppRoute
import com.bacamanga.presentation.collection.CollectionScreen
import com.bacamanga.presentation.collection.CollectionViewModel
import com.bacamanga.presentation.detail.ComicDetailScreen
import com.bacamanga.presentation.detail.ComicDetailViewModel
import com.bacamanga.presentation.explore.ExploreScreen
import com.bacamanga.presentation.explore.ExploreViewModel
import com.bacamanga.presentation.home.HomeScreen
import com.bacamanga.presentation.home.HomeViewModel
import com.bacamanga.presentation.profile.AboutScreen
import com.bacamanga.presentation.profile.EditProfileScreen
import com.bacamanga.presentation.profile.ProfileScreen
import com.bacamanga.presentation.profile.ProfileViewModel
import com.bacamanga.presentation.profile.RelayOnboardingHost
import com.bacamanga.presentation.profile.RelaySettingsScreen
import com.bacamanga.presentation.profile.SettingsScreen
import com.bacamanga.presentation.splash.SplashScreen
import com.bacamanga.reader.ReaderScreen
import com.bacamanga.reader.ReaderViewModel
import com.bacamanga.ui.theme.BacaMangaTheme

private data class BottomNavTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val route: AppRoute,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        DisplayRefreshRateHelper.configureAdaptiveRefreshRate(this)
        val container = (application as BacaMangaApp).container

        setContent {
            val themeMode by container.preferencesRepository.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)

            BacaMangaTheme(themeMode = themeMode) {
                BacaMangaRoot(container = container)
            }
        }
    }
}

@Composable
private fun BacaMangaRoot(container: com.bacamanga.di.AppContainer) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val authState by container.authRepository.authState
        .collectAsStateWithLifecycle(initialValue = AuthState.Loading)

    var pendingReadTarget by remember { mutableStateOf<PendingReadTarget?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = remember(snackbarHostState, coroutineScope) {
        { msg ->
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    val bottomTabs = remember {
        listOf(
            BottomNavTab(
                "Beranda",
                Icons.Rounded.Home,
                Icons.Outlined.Home,
                AppRoute.Home,
                "nav_home"
            ),
            BottomNavTab(
                "Jelajah",
                Icons.Rounded.Explore,
                Icons.Outlined.Explore,
                AppRoute.Explore(),
                "nav_explore"
            ),
            BottomNavTab(
                "Koleksi",
                Icons.Rounded.Bookmark,
                Icons.Outlined.BookmarkBorder,
                AppRoute.Collection(),
                "nav_collection"
            ),
            BottomNavTab(
                "Profil",
                Icons.Rounded.Person,
                Icons.Outlined.Person,
                AppRoute.Profile,
                "nav_profile"
            )
        )
    }

    val showBottomBar = currentDestination?.let { dest ->
        dest.hasRoute<AppRoute.Home>() ||
                dest.hasRoute<AppRoute.Explore>() ||
                dest.hasRoute<AppRoute.Collection>() ||
                dest.hasRoute<AppRoute.Profile>()
    } ?: false

    val openChapterWithAuthGate: (String, String, String, Int) -> Unit =
        { mangaId, mangaTitle, chapterId, startPage ->
            android.util.Log.d(
                "BacaMangaNav",
                "openChapterWithAuthGate: mangaId=$mangaId, chapterId=$chapterId, authState=${authState::class.simpleName}"
            )
            if (chapterId.isBlank() || mangaId.isBlank()) {
                android.util.Log.e(
                    "BacaMangaNav",
                    "Blocked invalid read target: mangaId=$mangaId, chapterId=$chapterId"
                )
            } else if (authState is AuthState.Authenticated) {
                navController.navigate(AppRoute.Reader(mangaId, chapterId, startPage))
            } else {
                pendingReadTarget = PendingReadTarget(mangaId, mangaTitle, chapterId, startPage)
                navController.navigate(AppRoute.Login(hasPendingRead = true))
            }
        }

    val handlePostAuthNavigation: () -> Unit = {
        val pending = pendingReadTarget
        pendingReadTarget = null
        if (pending != null) {
            navController.navigate(
                AppRoute.Reader(pending.mangaId, pending.chapterId, pending.startPage)
            ) {
                popUpTo(AppRoute.Login(hasPendingRead = true)) { inclusive = true }
            }
        } else {
            navController.navigate(AppRoute.Home) {
                popUpTo(navController.graph.findStartDestination().id) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = if (currentDestination?.hasRoute<AppRoute.Reader>() == true ||
            currentDestination?.hasRoute<AppRoute.Splash>() == true
        ) {
            WindowInsets(0, 0, 0, 0)
        } else {
            ScaffoldDefaults.contentWindowInsets
        },
        bottomBar = {
            if (showBottomBar && currentDestination != null) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    bottomTabs.forEach { tab ->
                        val selected = when (tab.route) {
                            is AppRoute.Home -> currentDestination.hasRoute<AppRoute.Home>()
                            is AppRoute.Explore -> currentDestination.hasRoute<AppRoute.Explore>()
                            is AppRoute.Collection -> currentDestination.hasRoute<AppRoute.Collection>()
                            is AppRoute.Profile -> currentDestination.hasRoute<AppRoute.Profile>()
                            else -> false
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(AppRoute.Home) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = AppRoute.Splash,
                enterTransition = { fadeIn(animationSpec = tween(220)) },
                exitTransition = { fadeOut(animationSpec = tween(180)) },
                popEnterTransition = { fadeIn(animationSpec = tween(220)) },
                popExitTransition = { fadeOut(animationSpec = tween(180)) }
            ) {
                composable<AppRoute.Splash> {
                    SplashScreen(
                        onFinished = {
                            navController.navigate(AppRoute.Home) {
                                popUpTo<AppRoute.Splash> { inclusive = true }
                            }
                        }
                    )
                }

                composable<AppRoute.Home> {
                    val homeViewModel: HomeViewModel = viewModel(
                        factory = HomeViewModel.Factory(
                            authRepository = container.authRepository,
                            mangaRepository = container.mangaRepository,
                            collectionRepository = container.collectionRepository
                        )
                    )
                    HomeScreen(
                        viewModel = homeViewModel,
                        authState = authState,
                        onComicClick = { mangaId ->
                            navController.navigate(AppRoute.ComicDetail(mangaId))
                        },
                        onReadChapter = openChapterWithAuthGate,
                        onShowMessage = showMessage,
                        onOpenSearch = {
                            navController.navigate(AppRoute.Explore())
                        },
                        onOpenProfile = {
                            navController.navigate(AppRoute.Profile) {
                                popUpTo(AppRoute.Home) { saveState = true }
                                launchSingleTop = true
                            }
                        },
                        onOpenHistory = {
                            navController.navigate(AppRoute.Collection(initialTab = 2))
                        },
                        onSeeAllCategory = { category, sort ->
                            navController.navigate(
                                AppRoute.Explore(
                                    initialCategory = category.name,
                                    initialSort = sort.name
                                )
                            )
                        }
                    )
                }

                composable<AppRoute.Explore> { backStack ->
                    val route = backStack.toRoute<AppRoute.Explore>()
                    val initCat = runCatching { ComicCategory.valueOf(route.initialCategory) }
                        .getOrDefault(ComicCategory.SEMUA)
                    val initSort = runCatching { SortOption.valueOf(route.initialSort) }
                        .getOrDefault(SortOption.POPULAR)

                    val exploreViewModel: ExploreViewModel = viewModel(
                        factory = ExploreViewModel.Factory(
                            authRepository = container.authRepository,
                            mangaRepository = container.mangaRepository,
                            collectionRepository = container.collectionRepository,
                            initialCategory = initCat,
                            initialSort = initSort
                        )
                    )
                    ExploreScreen(
                        viewModel = exploreViewModel,
                        onComicClick = { mangaId ->
                            navController.navigate(AppRoute.ComicDetail(mangaId))
                        },
                        onReadChapter = openChapterWithAuthGate,
                        onShowMessage = showMessage
                    )
                }

                composable<AppRoute.Collection> { backStack ->
                    val route = backStack.toRoute<AppRoute.Collection>()
                    val collectionViewModel: CollectionViewModel = viewModel(
                        factory = CollectionViewModel.Factory(
                            authRepository = container.authRepository,
                            mangaRepository = container.mangaRepository,
                            collectionRepository = container.collectionRepository
                        )
                    )
                    CollectionScreen(
                        viewModel = collectionViewModel,
                        initialTab = route.initialTab,
                        onComicClick = { mangaId ->
                            navController.navigate(AppRoute.ComicDetail(mangaId))
                        },
                        onResumeReading = { mangaId, mangaTitle, chapterId, startPage ->
                            openChapterWithAuthGate(mangaId, mangaTitle, chapterId, startPage)
                        },
                        onShowMessage = showMessage
                    )
                }

                composable<AppRoute.Profile> {
                    val profileViewModel: ProfileViewModel = viewModel(
                        factory = ProfileViewModel.Factory(
                            container.authRepository,
                            container.preferencesRepository
                        )
                    )
                    ProfileScreen(
                        viewModel = profileViewModel,
                        onOpenLogin = {
                            pendingReadTarget = null
                            navController.navigate(AppRoute.Login(hasPendingRead = false))
                        },
                        onOpenRegister = {
                            pendingReadTarget = null
                            navController.navigate(AppRoute.Register(hasPendingRead = false))
                        },
                        onOpenEditProfile = { navController.navigate(AppRoute.EditProfile) },
                        onOpenSettings = { navController.navigate(AppRoute.Settings) },
                        onOpenHistory = { navController.navigate(AppRoute.Collection(initialTab = 2)) },
                        onOpenAbout = { navController.navigate(AppRoute.About) }
                    )
                }

                composable<AppRoute.EditProfile> {
                    val profileViewModel: ProfileViewModel = viewModel(
                        factory = ProfileViewModel.Factory(
                            container.authRepository,
                            container.preferencesRepository
                        )
                    )
                    EditProfileScreen(
                        viewModel = profileViewModel,
                        onBackClick = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.Settings> {
                    val profileViewModel: ProfileViewModel = viewModel(
                        factory = ProfileViewModel.Factory(
                            container.authRepository,
                            container.preferencesRepository
                        )
                    )
                    SettingsScreen(
                        viewModel = profileViewModel,
                        onBackClick = { navController.popBackStack() },
                        onOpenAbout = { navController.navigate(AppRoute.About) },
                        onOpenRelay = { navController.navigate(AppRoute.Relay) }
                    )
                }

                composable<AppRoute.Relay> {
                    RelaySettingsScreen(onBackClick = { navController.popBackStack() })
                }

                composable<AppRoute.About> {
                    AboutScreen(onBackClick = { navController.popBackStack() })
                }

                composable<AppRoute.ComicDetail> { backStack ->
                    val route = backStack.toRoute<AppRoute.ComicDetail>()
                    val detailViewModel: ComicDetailViewModel = viewModel(
                        factory = ComicDetailViewModel.Factory(
                            mangaId = route.mangaId,
                            authRepository = container.authRepository,
                            mangaRepository = container.mangaRepository,
                            collectionRepository = container.collectionRepository
                        )
                    )
                    ComicDetailScreen(
                        viewModel = detailViewModel,
                        onBackClick = { navController.popBackStack() },
                        onReadChapter = openChapterWithAuthGate,
                        onShowMessage = showMessage
                    )
                }

                composable<AppRoute.Reader> { backStack ->
                    val route = backStack.toRoute<AppRoute.Reader>()
                    if (authState is AuthState.Unauthenticated) {
                        LoginScreen(
                            viewModel = viewModel(factory = AuthViewModel.Factory(container.authRepository)),
                            hasPendingRead = true,
                            onBackClick = { navController.popBackStack() },
                            onNavigateToRegister = {
                                navController.navigate(AppRoute.Register(hasPendingRead = true))
                            },
                            onLoginSuccess = handlePostAuthNavigation,
                            onRequireVerification = { email ->
                                navController.navigate(AppRoute.EmailVerification(email))
                            }
                        )
                    } else {
                        val readerViewModel: ReaderViewModel = viewModel(
                            key = "${route.mangaId}_${route.chapterId}",
                            factory = ReaderViewModel.Factory(
                                mangaId = route.mangaId,
                                chapterId = route.chapterId,
                                startPage = route.startPage,
                                authRepository = container.authRepository,
                                mangaRepository = container.mangaRepository,
                                collectionRepository = container.collectionRepository,
                                preferencesRepository = container.preferencesRepository
                            )
                        )
                        ReaderScreen(
                            viewModel = readerViewModel,
                            authState = authState,
                            onBackClick = { navController.popBackStack() },
                            onOpenChapterList = { navController.popBackStack() },
                            onUnauthorized = {
                                pendingReadTarget = PendingReadTarget(
                                    mangaId = route.mangaId,
                                    mangaTitle = "",
                                    chapterId = route.chapterId,
                                    startPage = route.startPage
                                )
                                navController.navigate(AppRoute.Login(hasPendingRead = true)) {
                                    popUpTo<AppRoute.Reader> { inclusive = true }
                                }
                            }
                        )
                    }
                }

                composable<AppRoute.Login> { backStack ->
                    val route = backStack.toRoute<AppRoute.Login>()
                    val authViewModel: AuthViewModel = viewModel(
                        factory = AuthViewModel.Factory(container.authRepository)
                    )
                    LoginScreen(
                        viewModel = authViewModel,
                        hasPendingRead = route.hasPendingRead,
                        onBackClick = {
                            pendingReadTarget = null
                            navController.popBackStack()
                        },
                        onNavigateToRegister = {
                            navController.navigate(AppRoute.Register(route.hasPendingRead))
                        },
                        onLoginSuccess = handlePostAuthNavigation,
                        onRequireVerification = { email ->
                            navController.navigate(AppRoute.EmailVerification(email))
                        }
                    )
                }

                composable<AppRoute.Register> { backStack ->
                    val route = backStack.toRoute<AppRoute.Register>()
                    val authViewModel: AuthViewModel = viewModel(
                        factory = AuthViewModel.Factory(container.authRepository)
                    )
                    RegisterScreen(
                        viewModel = authViewModel,
                        onBackClick = { navController.popBackStack() },
                        onNavigateToLogin = { navController.popBackStack() },
                        onRegisterSuccess = handlePostAuthNavigation,
                        onVerificationRequired = { email ->
                            navController.navigate(AppRoute.EmailVerification(email)) {
                                popUpTo(AppRoute.Register(route.hasPendingRead)) {
                                    inclusive = true
                                }
                            }
                        }
                    )
                }

                composable<AppRoute.EmailVerification> { backStack ->
                    val route = backStack.toRoute<AppRoute.EmailVerification>()
                    val authViewModel: AuthViewModel = viewModel(
                        factory = AuthViewModel.Factory(container.authRepository)
                    )
                    EmailVerificationScreen(
                        email = route.email,
                        viewModel = authViewModel,
                        onGoToLogin = {
                            navController.navigate(AppRoute.Login(hasPendingRead = pendingReadTarget != null)) {
                                popUpTo<AppRoute.EmailVerification> { inclusive = true }
                            }
                        },
                        onBackHome = {
                            pendingReadTarget = null
                            navController.navigate(AppRoute.Home) {
                                popUpTo<AppRoute.Home> { inclusive = true }
                            }
                        }
                    )
                }
            }

            RelayOnboardingHost()
        }
    }
}

private object ScaffoldDefaults {
    val contentWindowInsets: WindowInsets
        @Composable get() = androidx.compose.material3.ScaffoldDefaults.contentWindowInsets
}