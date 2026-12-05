package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarRate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.Listing
import com.example.model.ListingStatus
import com.example.model.SellerRatingSummary
import com.example.model.UserProfile
import com.example.model.UserReview
import com.example.ui.UiState
import com.example.ui.components.ListingImage
import com.example.ui.components.RatingBadge
import com.example.ui.components.ReviewDialog
import com.example.ui.components.formatListingOfferHeadline
import com.example.ui.components.formatTimestampLabel
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LanguageSelectorBar
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.localizedLabel
import com.example.ui.theme.StarGold
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListingDetailScreen(
    listingState: UiState<Listing?>,
    currentUserId: String,
    ratingsByUser: Map<String, SellerRatingSummary>,
    onBack: () -> Unit,
    onContactSeller: suspend (Listing, String) -> Result<String>,
    onNavigateToChat: (String) -> Unit,
    onOpenSellerProfile: (String) -> Unit,
    onToggleSoldStatus: (String, ListingStatus) -> Unit,
    onDeleteListing: (String) -> Unit,
    onSubmitReview: suspend (targetUserId: String, rating: Int, comment: String) -> Result<Unit>,
) {
    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    var isStartingChat by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showReviewDialog by remember { mutableStateOf(false) }

    val listing = (listingState as? UiState.Success)?.data

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = strings.backCd,
                        )
                    }
                },
                title = { Text(strings.detailTitle) },
            )
        },
        bottomBar = {
            if (listing != null) {
                Surface(
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val isOwner = listing.sellerId == currentUserId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (isOwner) {
                            val isSold = listing.statusEnum() == ListingStatus.SOLD
                            Button(
                                onClick = {
                                    onToggleSoldStatus(
                                        listing.id,
                                        if (isSold) ListingStatus.ACTIVE else ListingStatus.SOLD
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("toggle_sold_button"),
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isSold) strings.relistActive else strings.markAsSold)
                            }
                            OutlinedButton(
                                onClick = { showDeleteConfirm = true },
                                modifier = Modifier
                                    .heightIn(min = 50.dp)
                                    .testTag("delete_listing_button"),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.deleteCd)
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (isStartingChat) return@Button
                                    isStartingChat = true
                                    scope.launch {
                                        val res = onContactSeller(
                                            listing,
                                            "${strings.defaultChatStarterPrefix} ${listing.title}",
                                        )
                                        isStartingChat = false
                                        res.onSuccess { convId -> onNavigateToChat(convId) }
                                    }
                                },
                                enabled = !isStartingChat,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("contact_seller_button"),
                            ) {
                                if (isStartingChat) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Chat,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.contactSeller, style = MaterialTheme.typography.titleMedium)
                                }
                            }
                            OutlinedButton(
                                onClick = { showReviewDialog = true },
                                modifier = Modifier
                                    .heightIn(min = 52.dp)
                                    .testTag("rate_seller_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.StarRate,
                                    contentDescription = strings.rateSellerCd,
                                    tint = StarGold,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            when (listingState) {
                is UiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                is UiState.Error -> {
                    Text(
                        text = listingState.message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                }

                is UiState.Success -> {
                    if (listing == null) {
                        Text(
                            text = strings.listingUnavailable,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 620.dp)
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            ListingImage(
                                imageData = listing.imageData,
                                category = listing.categoryEnum(),
                                contentDescription = listing.title,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(280.dp),
                            )

                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Text(
                                            text = listing.categoryEnum().localizedLabel(strings),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                    ) {
                                        Text(
                                            text = listing.conditionEnum().localizedLabel(strings),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                    ) {
                                        Text(
                                            text = listing.offerTypeEnum().localizedLabel(strings),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }

                                Text(
                                    text = formatListingOfferHeadline(listing, strings),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )

                                if (listing.exchangeWanted.isNotBlank()) {
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(
                                                text = strings.exchangeWantedSectionTitle,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = listing.exchangeWanted,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = listing.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocationOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${listing.city} • ${strings.publishedLabel} ${formatTimestampLabel(listing.createdAt, language, strings)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = strings.descriptionSectionTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = listing.description,
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                    }
                                }

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.medium)
                                        .clickable { onOpenSellerProfile(listing.sellerId) }
                                        .testTag("seller_profile_card"),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = listing.sellerName.take(1).ifBlank { "S" },
                                                style = MaterialTheme.typography.titleLarge,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = listing.sellerName,
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                            Text(
                                                text = strings.viewSellerReviewsHint,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        RatingBadge(summary = ratingsByUser[listing.sellerId])
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && listing != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(strings.deleteListingTitle) },
            text = { Text("${strings.deleteListingConfirmPrefix} «${listing.title}» ?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteListing(listing.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(strings.deleteConfirmBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(strings.cancelBtn)
                }
            },
        )
    }

    if (showReviewDialog && listing != null) {
        ReviewDialog(
            targetUserName = listing.sellerName,
            onDismiss = { showReviewDialog = false },
            onSubmit = { rating, comment ->
                showReviewDialog = false
                scope.launch {
                    onSubmitReview(listing.sellerId, rating, comment)
                }
            },
        )
    }
}

@Composable
fun ProfileScreen(
    profile: UserProfile?,
    myListingsState: UiState<List<Listing>>,
    reviews: List<UserReview>,
    ratingSummary: SellerRatingSummary?,
    onUpdateProfile: suspend (displayName: String, city: String, bio: String) -> Result<Unit>,
    onListingClick: (String) -> Unit,
    onToggleSoldStatus: (String, ListingStatus) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current
    val currentLanguage = LocalAppLanguage.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = (profile?.displayName?.take(1)?.ifBlank { "S" } ?: "S"),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile?.displayName?.ifBlank { strings.profileDefaultName } ?: strings.profileDefaultName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = profile?.city?.ifBlank { strings.defaultCity } ?: strings.defaultCity,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        RatingBadge(summary = ratingSummary)
                    }

                    if (!profile?.bio.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = profile?.bio.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = strings.languageSectionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LanguageSelectorBar(
                        currentLanguage = currentLanguage,
                        onSelectLanguage = onSelectLanguage,
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showEditDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("edit_profile_button"),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.editAccount)
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_button"),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = strings.signOut, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.signOut)
                        }
                    }
                }
            }
        }

        item {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(strings.myListingsTab) },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("${strings.myReviewsTab} (${reviews.size})") },
                )
            }
        }

        if (selectedTab == 0) {
            when (myListingsState) {
                is UiState.Loading -> {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Text(myListingsState.message, color = MaterialTheme.colorScheme.error)
                    }
                }
                is UiState.Success -> {
                    if (myListingsState.data.isEmpty()) {
                        item {
                            Text(
                                text = strings.noMyListings,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    } else {
                        items(myListingsState.data, key = { it.id }) { item ->
                            val isSold = item.statusEnum() == ListingStatus.SOLD
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onListingClick(item.id) },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ListingImage(
                                        imageData = item.imageData,
                                        category = item.categoryEnum(),
                                        contentDescription = item.title,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(MaterialTheme.shapes.small),
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${formatListingOfferHeadline(item, strings)} • ${item.statusEnum().localizedLabel(strings)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isSold) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            onToggleSoldStatus(
                                                item.id,
                                                if (isSold) ListingStatus.ACTIVE else ListingStatus.SOLD
                                            )
                                        }
                                    ) {
                                        Text(if (isSold) strings.activateBtn else strings.soldBtn)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (reviews.isEmpty()) {
                item {
                    Text(
                        text = strings.noMyReviews,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                items(reviews, key = { it.id }) { review ->
                    ReviewItemCard(review)
                }
            }
        }
    }

    if (showEditDialog) {
        EditProfileDialog(
            initialName = profile?.displayName ?: "",
            initialCity = profile?.city ?: strings.defaultCity,
            initialBio = profile?.bio ?: "",
            onDismiss = { showEditDialog = false },
            onSave = { name, city, bio ->
                showEditDialog = false
                scope.launch {
                    onUpdateProfile(name, city, bio)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellerProfileScreen(
    sellerId: String,
    currentUserId: String,
    sellerProfileState: UiState<UserProfile?>,
    sellerListings: List<Listing>,
    sellerReviews: List<UserReview>,
    ratingSummary: SellerRatingSummary?,
    onBack: () -> Unit,
    onListingClick: (String) -> Unit,
    onSubmitReview: suspend (targetUserId: String, rating: Int, comment: String) -> Result<Unit>,
) {
    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current
    var showReviewDialog by remember { mutableStateOf(false) }
    val profile = (sellerProfileState as? UiState.Success)?.data
    val displayName = profile?.displayName?.ifBlank { null }
        ?: sellerListings.firstOrNull()?.sellerName
        ?: strings.profileDefaultName

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.backCd)
                    }
                },
                title = { Text(strings.sellerProfileTitle) },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = displayName.take(1),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(displayName, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = profile?.city?.ifBlank { strings.defaultCity } ?: strings.defaultCity,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            RatingBadge(summary = ratingSummary)
                        }
                        if (!profile?.bio.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(profile?.bio.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                        }
                        if (sellerId != currentUserId) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = { showReviewDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("seller_screen_rate_button"),
                            ) {
                                Icon(Icons.Rounded.StarRate, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.addReviewButton)
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "${strings.reviewsTitle} (${sellerReviews.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (sellerReviews.isEmpty()) {
                item {
                    Text(
                        text = strings.noReviewsYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(sellerReviews, key = { it.id }) { review ->
                    ReviewItemCard(review)
                }
            }

            if (sellerListings.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${strings.sellerActiveProducts} (${sellerListings.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                items(sellerListings, key = { it.id }) { item ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onListingClick(item.id) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ListingImage(
                                imageData = item.imageData,
                                category = item.categoryEnum(),
                                contentDescription = item.title,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(MaterialTheme.shapes.small),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Text(
                                    text = formatListingOfferHeadline(item, strings),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReviewDialog) {
        ReviewDialog(
            targetUserName = displayName,
            onDismiss = { showReviewDialog = false },
            onSubmit = { rating, comment ->
                showReviewDialog = false
                scope.launch {
                    onSubmitReview(sellerId, rating, comment)
                }
            },
        )
    }
}

@Composable
private fun ReviewItemCard(review: UserReview) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = review.reviewerName,
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = StarGold,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = String.format(Locale.US, "%d / 5", review.rating.toInt()),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (review.comment.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = review.comment,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatTimestampLabel(review.updatedAt ?: review.createdAt, language, strings),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EditProfileDialog(
    initialName: String,
    initialCity: String,
    initialBio: String,
    onDismiss: () -> Unit,
    onSave: (name: String, city: String, bio: String) -> Unit,
) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf(initialName) }
    var city by remember { mutableStateOf(initialCity) }
    var bio by remember { mutableStateOf(initialBio) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.editProfileTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 60) name = it },
                    label = { Text(strings.displayNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { if (it.length <= 50) city = it },
                    label = { Text(strings.cityLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { if (it.length <= 250) bio = it },
                    label = { Text(strings.bioLabel) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(name.trim(), city.trim(), bio.trim())
                    }
                }
            ) {
                Text(strings.saveBtn)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelBtn)
            }
        },
    )
}
