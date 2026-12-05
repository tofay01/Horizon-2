package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.isFirebaseInitialized
import com.example.auth.signOutUser
import com.example.data.MarketplaceRepository
import com.example.ui.MarketplaceViewModel
import com.example.ui.UiState
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.LanguagePreferences
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.CreateProfileScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.ListingDetailScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.PublishListingScreen
import com.example.ui.screens.SellerProfileScreen
import com.example.ui.theme.SouqnaTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object NavRoutes {
    const val EXPLORE = "explore"
    const val PUBLISH = "publish"
    const val CHATS = "chats"
    const val PROFILE = "profile"
    const val LISTING_DETAIL = "listing/{listingId}"
    const val CHAT_DETAIL = "chat/{conversationId}"
    const val SELLER_PROFILE = "seller/{userId}"

    fun listingDetail(listingId: String): String = "listing/${Uri.encode(listingId)}"
    fun chatDetail(conversationId: String): String = "chat/${Uri.encode(conversationId)}"
    fun sellerProfile(userId: String): String = "seller/${Uri.encode(userId)}"
}

private enum class TopTab(
    val route: String,
    val icon: ImageVector,
    val tag: String,
) {
    EXPLORE(NavRoutes.EXPLORE, Icons.Rounded.Storefront, "nav_explore"),
    PUBLISH(NavRoutes.PUBLISH, Icons.Rounded.AddCircle, "nav_publish"),
    CHATS(NavRoutes.CHATS, Icons.AutoMirrored.Rounded.Chat, "nav_chats"),
    PROFILE(NavRoutes.PROFILE, Icons.Rounded.Person, "nav_profile");

    fun label(strings: AppStrings): String = when (this) {
        EXPLORE -> strings.navExplore
        PUBLISH -> strings.navPublish
        CHATS -> strings.navChats
        PROFILE -> strings.navProfile
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            var selectedLanguage by remember {
                mutableStateOf(LanguagePreferences.load(context))
            }
            val onSelectLanguage: (AppLanguage) -> Unit = { lang ->
                selectedLanguage = lang
                LanguagePreferences.save(context, lang)
            }

            SouqnaTheme(language = selectedLanguage) {
                AppContent(onSelectLanguage = onSelectLanguage)
            }
        }
    }
}

@Composable
fun AppContent(onSelectLanguage: (AppLanguage) -> Unit) {
    val context = LocalContext.current
    val firebaseReady = remember(context) { isFirebaseInitialized(context) }
    var currentUser by remember(firebaseReady) {
        mutableStateOf(
            if (firebaseReady) runCatching { Firebase.auth.currentUser }.getOrNull() else null
        )
    }

    if (firebaseReady) {
        DisposableEffect(Unit) {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            Firebase.auth.addAuthStateListener(listener)
            onDispose { Firebase.auth.removeAuthStateListener(listener) }
        }
    }

    val user = currentUser
    if (!firebaseReady || user == null) {
        AuthScreen(
            firebaseReady = firebaseReady,
            onAuthSuccess = {
                if (firebaseReady) {
                    currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
                }
            },
            onSelectLanguage = onSelectLanguage,
        )
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: MarketplaceViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        MarketplaceViewModel(MarketplaceRepository(db), uid)
                    }
                },
            )
            val userProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
            val needsProfileSetup = userProfile?.let { !it.profileCompleted && it.bio.isBlank() } == true
            if (needsProfileSetup) {
                userProfile?.let { pendingProfile ->
                    CreateProfileScreen(
                        initialProfile = pendingProfile,
                        onSaveProfile = viewModel::updateProfile,
                        onSelectLanguage = onSelectLanguage,
                    )
                }
            } else {
                SouqnaMainShell(
                    viewModel = viewModel,
                    onSelectLanguage = onSelectLanguage,
                )
            }
        }
    }
}

@Composable
private fun SouqnaMainShell(
    viewModel: MarketplaceViewModel,
    onSelectLanguage: (AppLanguage) -> Unit,
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val strings = LocalAppStrings.current

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showTopNavChrome = currentRoute in TopTab.entries.map { it.route }

    val actionNotice by viewModel.actionNotice.collectAsStateWithLifecycle()
    LaunchedEffect(actionNotice, strings) {
        val notice = actionNotice
        if (notice != null) {
            snackbarHostState.showSnackbar(notice.resolve(strings))
            viewModel.consumeActionNotice()
        }
    }

    val userProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val filteredListingsState by viewModel.filteredListingsState.collectAsStateWithLifecycle()
    val activeListingsState by viewModel.activeListingsState.collectAsStateWithLifecycle()
    val myListingsState by viewModel.myListingsState.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val publicReviewsState by viewModel.publicReviewsState.collectAsStateWithLifecycle()
    val ratingsByUser by viewModel.ratingsByUser.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()

    val activeListings = (activeListingsState as? UiState.Success)?.data.orEmpty()
    val availableCities = remember(activeListings, strings.presetCities) {
        val fromListings = activeListings.map { it.city.trim() }.filter { it.isNotBlank() }
        (fromListings + strings.presetCities).distinct()
    }

    val navigateTopLevel: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showTopNavChrome && !useRail) {
                    NavigationBar {
                        TopTab.entries.forEach { tab ->
                            val label = tab.label(strings)
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showTopNavChrome && useRail) {
                    NavigationRail {
                        TopTab.entries.forEach { tab ->
                            val label = tab.label(strings)
                            NavigationRailItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = NavRoutes.EXPLORE,
                    modifier = Modifier.weight(1f).fillMaxSize(),
                ) {
                    composable(NavRoutes.EXPLORE) {
                        ExploreScreen(
                            listingsState = filteredListingsState,
                            filterState = filterState,
                            availableCities = availableCities,
                            ratingsByUser = ratingsByUser,
                            userCity = userProfile?.city?.ifBlank { strings.defaultCity } ?: strings.defaultCity,
                            onSearchChange = viewModel::updateSearchQuery,
                            onSelectCategory = viewModel::selectCategory,
                            onSelectCity = viewModel::selectCity,
                            onSelectCondition = viewModel::selectCondition,
                            onSelectOfferType = viewModel::selectOfferType,
                            onClearFilters = viewModel::clearFilters,
                            onListingClick = { id ->
                                navController.navigate(NavRoutes.listingDetail(id))
                            },
                            onPublishClick = { navigateTopLevel(NavRoutes.PUBLISH) },
                            onSelectLanguage = onSelectLanguage,
                            modifier = Modifier.statusBarsPadding(),
                        )
                    }

                    composable(NavRoutes.PUBLISH) {
                        PublishListingScreen(
                            defaultCity = userProfile?.city ?: strings.defaultCity,
                            onPublish = viewModel::publishListing,
                            onPublishedSuccess = { newId ->
                                navigateTopLevel(NavRoutes.EXPLORE)
                                navController.navigate(NavRoutes.listingDetail(newId))
                            },
                            modifier = Modifier.statusBarsPadding(),
                        )
                    }

                    composable(NavRoutes.CHATS) {
                        ChatsListScreen(
                            conversationsState = conversationsState,
                            currentUserId = viewModel.currentUserId,
                            ratingsByUser = ratingsByUser,
                            onConversationClick = { convId ->
                                navController.navigate(NavRoutes.chatDetail(convId))
                            },
                            modifier = Modifier.statusBarsPadding(),
                        )
                    }

                    composable(NavRoutes.PROFILE) {
                        val allReviews = (publicReviewsState as? UiState.Success)?.data ?: emptyList()
                        val myReviews = remember(allReviews, viewModel.currentUserId) {
                            allReviews.filter { it.targetUserId == viewModel.currentUserId }
                        }
                        ProfileScreen(
                            profile = userProfile,
                            myListingsState = myListingsState,
                            reviews = myReviews,
                            ratingSummary = ratingsByUser[viewModel.currentUserId],
                            onUpdateProfile = viewModel::updateProfile,
                            onListingClick = { id ->
                                navController.navigate(NavRoutes.listingDetail(id))
                            },
                            onToggleSoldStatus = viewModel::markListingStatus,
                            onSelectLanguage = onSelectLanguage,
                            onSignOut = {
                                signOutUser(credentialManager, scope)
                            },
                            modifier = Modifier.statusBarsPadding(),
                        )
                    }

                    composable(
                        route = NavRoutes.LISTING_DETAIL,
                        arguments = listOf(navArgument("listingId") { type = NavType.StringType }),
                    ) { entry ->
                        val listingId = entry.arguments?.getString("listingId").orEmpty()
                        val listingState by remember(listingId) {
                            viewModel.observeListingDetail(listingId)
                        }.collectAsStateWithLifecycle(initialValue = UiState.Loading)

                        ListingDetailScreen(
                            listingState = listingState,
                            currentUserId = viewModel.currentUserId,
                            ratingsByUser = ratingsByUser,
                            onBack = { navController.popBackStack() },
                            onContactSeller = viewModel::contactSeller,
                            onNavigateToChat = { convId ->
                                navController.navigate(NavRoutes.chatDetail(convId))
                            },
                            onOpenSellerProfile = { sellerId ->
                                navController.navigate(NavRoutes.sellerProfile(sellerId))
                            },
                            onToggleSoldStatus = viewModel::markListingStatus,
                            onDeleteListing = { id ->
                                viewModel.deleteListing(id) { navController.popBackStack() }
                            },
                            onSubmitReview = viewModel::submitUserReview,
                        )
                    }

                    composable(
                        route = NavRoutes.CHAT_DETAIL,
                        arguments = listOf(navArgument("conversationId") { type = NavType.StringType }),
                    ) { entry ->
                        val convId = entry.arguments?.getString("conversationId").orEmpty()
                        val convState by remember(convId) {
                            viewModel.observeConversationFlow(convId)
                        }.collectAsStateWithLifecycle(initialValue = UiState.Loading)
                        val msgsState by remember(convId) {
                            viewModel.observeMessagesFlow(convId)
                        }.collectAsStateWithLifecycle(initialValue = UiState.Loading)

                        ChatDetailScreen(
                            conversationState = convState,
                            messagesState = msgsState,
                            currentUserId = viewModel.currentUserId,
                            onBack = { navController.popBackStack() },
                            onOpenSellerProfile = { uid ->
                                navController.navigate(NavRoutes.sellerProfile(uid))
                            },
                            onOpenListing = { lid ->
                                navController.navigate(NavRoutes.listingDetail(lid))
                            },
                            onSendMessage = viewModel::sendMessage,
                            onSubmitReview = viewModel::submitUserReview,
                        )
                    }

                    composable(
                        route = NavRoutes.SELLER_PROFILE,
                        arguments = listOf(navArgument("userId") { type = NavType.StringType }),
                    ) { entry ->
                        val targetUid = entry.arguments?.getString("userId").orEmpty()
                        val sellerProfileState by remember(targetUid) {
                            viewModel.observeUserProfileFlow(targetUid)
                        }.collectAsStateWithLifecycle(initialValue = UiState.Loading)

                        val sellerListings = remember(activeListings, targetUid) {
                            activeListings.filter { it.sellerId == targetUid }
                        }
                        val allReviews = (publicReviewsState as? UiState.Success)?.data ?: emptyList()
                        val sellerReviews = remember(allReviews, targetUid) {
                            allReviews.filter { it.targetUserId == targetUid }
                        }

                        SellerProfileScreen(
                            sellerId = targetUid,
                            currentUserId = viewModel.currentUserId,
                            sellerProfileState = sellerProfileState,
                            sellerListings = sellerListings,
                            sellerReviews = sellerReviews,
                            ratingSummary = ratingsByUser[targetUid],
                            onBack = { navController.popBackStack() },
                            onListingClick = { lid ->
                                navController.navigate(NavRoutes.listingDetail(lid))
                            },
                            onSubmitReview = viewModel::submitUserReview,
                        )
                    }
                }
            }
        }
    }
}
