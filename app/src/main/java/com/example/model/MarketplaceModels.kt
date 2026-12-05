package com.example.model

import androidx.annotation.Keep
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Chair
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.ui.graphics.vector.ImageVector
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ListingCategory(
    val arabicLabel: String,
    val icon: ImageVector,
) {
    FURNITURE("أثاث مستعمل وجديد", Icons.Rounded.Chair),
    ELECTRONICS("هواتف وإلكترونيات", Icons.Rounded.Smartphone),
    FASHION("ملابس وأحذية", Icons.Rounded.Checkroom),
    HOME_TOOLS("أدوات منزلية", Icons.Rounded.Kitchen),
    SMALL_BUSINESS("مشاريع صغيرة", Icons.Rounded.Storefront);

    companion object {
        fun safeFrom(raw: String?): ListingCategory =
            entries.firstOrNull { it.name == raw } ?: SMALL_BUSINESS
    }
}

enum class ListingCondition(val arabicLabel: String) {
    NEW("جديد"),
    USED("مستعمل"),
    HANDMADE("منتج مشروع صغير");

    companion object {
        fun safeFrom(raw: String?): ListingCondition =
            entries.firstOrNull { it.name == raw } ?: USED
    }
}

enum class ListingStatus(val arabicLabel: String) {
    ACTIVE("متاح للبيع"),
    SOLD("تم البيع");

    companion object {
        fun safeFrom(raw: String?): ListingStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class ListingOfferType(val icon: ImageVector) {
    SALE(Icons.Rounded.Sell),
    EXCHANGE(Icons.Rounded.SwapHoriz),
    SALE_OR_EXCHANGE(Icons.Rounded.SwapHoriz),
    FREE(Icons.Rounded.CardGiftcard);

    companion object {
        fun safeFrom(raw: String?): ListingOfferType =
            entries.firstOrNull { it.name == raw } ?: SALE
    }
}

val DefaultMarketplaceCities = listOf(
    "الرياض",
    "جدة",
    "الدمام",
    "مكة المكرمة",
    "المدينة المنورة",
    "الخبر",
    "الطائف",
    "أبها",
    "تبوك",
    "بريدة",
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val city: String = "الرياض",
    val bio: String = "",
    val avatarUrl: String = "",
    val profileCompleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Listing(
    @DocumentId val id: String = "",
    val sellerId: String = "",
    val sellerName: String = "",
    val title: String = "",
    val description: String = "",
    val price: Double = 0.0,
    val currency: String = "ر.س",
    val category: String = ListingCategory.FURNITURE.name,
    val condition: String = ListingCondition.USED.name,
    val offerType: String = ListingOfferType.SALE.name,
    val exchangeWanted: String = "",
    val city: String = "الرياض",
    val status: String = ListingStatus.ACTIVE.name,
    val imageData: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun categoryEnum(): ListingCategory = ListingCategory.safeFrom(category)
    fun conditionEnum(): ListingCondition = ListingCondition.safeFrom(condition)
    fun statusEnum(): ListingStatus = ListingStatus.safeFrom(status)
    fun offerTypeEnum(): ListingOfferType = ListingOfferType.safeFrom(offerType)
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val listingId: String = "",
    val listingTitle: String = "",
    val listingPrice: Double = 0.0,
    val listingCity: String = "",
    val buyerId: String = "",
    val buyerName: String = "",
    val sellerId: String = "",
    val sellerName: String = "",
    val participantIds: List<String> = emptyList(),
    val lastMessage: String = "",
    val lastSenderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val participantIds: List<String> = emptyList(),
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserReview(
    @DocumentId val id: String = "",
    val reviewerId: String = "",
    val reviewerName: String = "",
    val targetUserId: String = "",
    val rating: Long = 5L,
    val comment: String = "",
    val visibility: String = "PUBLIC",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class SellerRatingSummary(
    val average: Double = 0.0,
    val count: Int = 0,
)
