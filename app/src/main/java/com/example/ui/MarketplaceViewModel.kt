package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MarketplaceRepository
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.Listing
import com.example.model.ListingCategory
import com.example.model.ListingCondition
import com.example.model.ListingOfferType
import com.example.model.ListingStatus
import com.example.model.SellerRatingSummary
import com.example.model.UserProfile
import com.example.model.UserReview
import com.example.ui.i18n.AppStrings
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ActionNotice {
    data object ListingPublished : ActionNotice
    data object ListingMarkedSold : ActionNotice
    data object ListingMarkedActive : ActionNotice
    data object ListingDeleted : ActionNotice
    data object ProfileSaved : ActionNotice
    data object ReviewSubmitted : ActionNotice
    data class CustomError(val message: String) : ActionNotice

    fun resolve(strings: AppStrings): String = when (this) {
        ListingPublished -> strings.publishSuccess
        ListingMarkedSold -> strings.msgListingMarkedSold
        ListingMarkedActive -> strings.msgListingMarkedActive
        ListingDeleted -> strings.msgListingDeleted
        ProfileSaved -> strings.msgProfileSaved
        ReviewSubmitted -> strings.msgReviewSubmitted
        is CustomError -> message
    }
}

data class ExploreFilterState(
    val searchQuery: String = "",
    val selectedCategory: ListingCategory? = null,
    val selectedCity: String? = null,
    val selectedCondition: ListingCondition? = null,
    val selectedOfferType: ListingOfferType? = null,
)

class MarketplaceViewModel(
    private val repository: MarketplaceRepository,
    val currentUserId: String,
) : ViewModel() {

    private val _filterState = MutableStateFlow(ExploreFilterState())
    val filterState: StateFlow<ExploreFilterState> = _filterState.asStateFlow()

    private val _actionNotice = MutableStateFlow<ActionNotice?>(null)
    val actionNotice: StateFlow<ActionNotice?> = _actionNotice.asStateFlow()

    val currentUserProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { error ->
            unwrapFirestoreError(error, "observeCurrentProfile")
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val activeListingsState: StateFlow<UiState<List<Listing>>> =
        repository.observeActiveListings()
            .toUiState("Error loading listings")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val myListingsState: StateFlow<UiState<List<Listing>>> =
        repository.observeMyListings()
            .toUiState("Error loading your listings")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations()
            .toUiState("Error loading chats")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val publicReviewsState: StateFlow<UiState<List<UserReview>>> =
        repository.observePublicReviews()
            .toUiState("Error loading reviews")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val ratingsByUser: StateFlow<Map<String, SellerRatingSummary>> =
        publicReviewsState.map { state ->
            when (state) {
                is UiState.Success -> state.data
                    .groupBy { it.targetUserId }
                    .mapValues { (_, reviews) ->
                        val avg = reviews.map { it.rating.toDouble() }.average()
                        SellerRatingSummary(average = avg, count = reviews.size)
                    }
                else -> emptyMap()
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val filteredListingsState: StateFlow<UiState<List<Listing>>> =
        combine(activeListingsState, filterState) { listingsState, filters ->
            when (listingsState) {
                is UiState.Loading -> UiState.Loading
                is UiState.Error -> listingsState
                is UiState.Success -> {
                    val q = filters.searchQuery.trim()
                    val filtered = listingsState.data.filter { item ->
                        val matchesQuery = q.isEmpty() ||
                            item.title.contains(q, ignoreCase = true) ||
                            item.description.contains(q, ignoreCase = true) ||
                            item.exchangeWanted.contains(q, ignoreCase = true) ||
                            item.city.contains(q, ignoreCase = true) ||
                            item.sellerName.contains(q, ignoreCase = true)
                        val matchesCategory = filters.selectedCategory == null ||
                            item.categoryEnum() == filters.selectedCategory
                        val matchesCity = filters.selectedCity == null ||
                            item.city.equals(filters.selectedCity, ignoreCase = true)
                        val matchesCondition = filters.selectedCondition == null ||
                            item.conditionEnum() == filters.selectedCondition
                        val matchesOfferType = filters.selectedOfferType == null ||
                            item.offerTypeEnum() == filters.selectedOfferType
                        matchesQuery && matchesCategory && matchesCity && matchesCondition && matchesOfferType
                    }
                    UiState.Success(filtered)
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    init {
        viewModelScope.launch {
            val firebaseUser = Firebase.auth.currentUser
            val fallbackName = firebaseUser?.displayName?.takeIf { it.isNotBlank() } ?: "Horizon"
            val avatarUrl = firebaseUser?.photoUrl?.toString()
            repository.ensureUserProfile(fallbackName, avatarUrl)
        }
    }

    fun updateSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(searchQuery = query)
    }

    fun selectCategory(category: ListingCategory?) {
        val current = _filterState.value.selectedCategory
        _filterState.value = _filterState.value.copy(
            selectedCategory = if (current == category) null else category
        )
    }

    fun selectCity(city: String?) {
        val current = _filterState.value.selectedCity
        _filterState.value = _filterState.value.copy(
            selectedCity = if (current == city) null else city
        )
    }

    fun selectCondition(condition: ListingCondition?) {
        val current = _filterState.value.selectedCondition
        _filterState.value = _filterState.value.copy(
            selectedCondition = if (current == condition) null else condition
        )
    }

    fun selectOfferType(offerType: ListingOfferType?) {
        val current = _filterState.value.selectedOfferType
        _filterState.value = _filterState.value.copy(
            selectedOfferType = if (current == offerType) null else offerType
        )
    }

    fun clearFilters() {
        _filterState.value = ExploreFilterState()
    }

    fun consumeActionNotice() {
        _actionNotice.value = null
    }

    fun observeListingDetail(listingId: String): Flow<UiState<Listing?>> =
        repository.observeListing(listingId).toUiState("Error loading listing")

    fun observeUserProfileFlow(userId: String): Flow<UiState<UserProfile?>> =
        repository.observeUserProfile(userId).toUiState("Error loading profile")

    fun observeConversationFlow(conversationId: String): Flow<UiState<Conversation?>> =
        repository.observeConversation(conversationId).toUiState("Error loading conversation")

    fun observeMessagesFlow(conversationId: String): Flow<UiState<List<ChatMessage>>> =
        repository.observeMessages(conversationId).toUiState("Error loading messages")

    suspend fun publishListing(
        title: String,
        description: String,
        price: Double,
        category: ListingCategory,
        condition: ListingCondition,
        offerType: ListingOfferType,
        exchangeWanted: String,
        city: String,
        imageData: String?,
    ): Result<String> {
        val sellerName = currentUserProfile.value?.displayName?.takeIf { it.isNotBlank() }
            ?: Firebase.auth.currentUser?.displayName
            ?: "Horizon"
        val res = repository.createListing(
            sellerName = sellerName,
            title = title,
            description = description,
            price = price,
            category = category,
            condition = condition,
            offerType = offerType,
            exchangeWanted = exchangeWanted,
            city = city,
            imageData = imageData,
        )
        res.onSuccess { _actionNotice.value = ActionNotice.ListingPublished }
            .onFailure { _actionNotice.value = ActionNotice.CustomError(it.localizedMessage ?: "Error") }
        return res
    }

    fun markListingStatus(listingId: String, status: ListingStatus) {
        viewModelScope.launch {
            repository.updateListingStatus(listingId, status)
                .onSuccess {
                    _actionNotice.value = if (status == ListingStatus.SOLD) {
                        ActionNotice.ListingMarkedSold
                    } else {
                        ActionNotice.ListingMarkedActive
                    }
                }
                .onFailure { _actionNotice.value = ActionNotice.CustomError(it.localizedMessage ?: "Error") }
        }
    }

    fun deleteListing(listingId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteListing(listingId)
                .onSuccess {
                    _actionNotice.value = ActionNotice.ListingDeleted
                    onDeleted()
                }
                .onFailure { _actionNotice.value = ActionNotice.CustomError(it.localizedMessage ?: "Error") }
        }
    }

    suspend fun contactSeller(listing: Listing, initialMessage: String): Result<String> {
        val buyerName = currentUserProfile.value?.displayName?.takeIf { it.isNotBlank() }
            ?: Firebase.auth.currentUser?.displayName
            ?: "Buyer"
        val res = repository.startOrSendMessage(listing, buyerName, initialMessage)
        res.onFailure { _actionNotice.value = ActionNotice.CustomError(it.localizedMessage ?: "Error") }
        return res
    }

    suspend fun sendMessage(conversation: Conversation, text: String): Result<Unit> {
        val myName = currentUserProfile.value?.displayName?.takeIf { it.isNotBlank() }
            ?: Firebase.auth.currentUser?.displayName
            ?: "User"
        val res = repository.sendMessageToConversation(conversation, myName, text)
        res.onFailure { _actionNotice.value = ActionNotice.CustomError(it.localizedMessage ?: "Error") }
        return res
    }

    suspend fun updateProfile(displayName: String, city: String, bio: String): Result<Unit> {
        val res = repository.updateUserProfile(displayName, city, bio)
        res.onSuccess { _actionNotice.value = ActionNotice.ProfileSaved }
            .onFailure { _actionNotice.value = ActionNotice.CustomError(it.localizedMessage ?: "Error") }
        return res
    }

    suspend fun submitUserReview(targetUserId: String, rating: Int, comment: String): Result<Unit> {
        val myName = currentUserProfile.value?.displayName?.takeIf { it.isNotBlank() }
            ?: Firebase.auth.currentUser?.displayName
            ?: "User"
        val res = repository.submitReview(targetUserId, myName, rating, comment)
        res.onSuccess { _actionNotice.value = ActionNotice.ReviewSubmitted }
            .onFailure { _actionNotice.value = ActionNotice.CustomError(it.localizedMessage ?: "Error") }
        return res
    }

    private fun <T> Flow<T>.toUiState(fallbackErrorMessage: String): Flow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error, fallbackErrorMessage)
                emit(UiState.Error(root.message ?: fallbackErrorMessage))
            }

    private fun unwrapFirestoreError(error: Throwable, context: String): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error in $context", rootError)
        return rootError
    }

    private companion object {
        const val TAG = "MarketplaceVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
