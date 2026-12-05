package com.example.data

import android.content.Context
import com.example.R
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.Listing
import com.example.model.ListingCategory
import com.example.model.ListingCondition
import com.example.model.ListingOfferType
import com.example.model.ListingStatus
import com.example.model.UserProfile
import com.example.model.UserReview
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MarketplaceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google أولاً.")
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfStillSignedIn(error, OperationType.GET, path, uid)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeActiveListings(): Flow<List<Listing>> = flow {
        val uid = requireUserId()
        val path = "listings"
        db.collection("listings")
            .whereEqualTo("status", ListingStatus.ACTIVE.name)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Listing::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logStreamErrorIfStillSignedIn(error, OperationType.LIST, path, uid)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeMyListings(): Flow<List<Listing>> = flow {
        val uid = requireUserId()
        val path = "listings"
        db.collection("listings")
            .whereEqualTo("sellerId", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Listing::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logStreamErrorIfStillSignedIn(error, OperationType.LIST, path, uid)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeListing(listingId: String): Flow<Listing?> = flow {
        val uid = requireUserId()
        require(listingId.isNotBlank()) { "Listing ID must not be blank" }
        val path = "listings/$listingId"
        db.collection("listings").document(listingId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(Listing::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfStillSignedIn(error, OperationType.GET, path, uid)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeConversations(): Flow<List<Conversation>> = flow {
        val uid = requireUserId()
        val path = "conversations"
        db.collection("conversations")
            .whereArrayContains("participantIds", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logStreamErrorIfStillSignedIn(error, OperationType.LIST, path, uid)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeConversation(conversationId: String): Flow<Conversation?> = flow {
        val uid = requireUserId()
        require(conversationId.isNotBlank()) { "Conversation ID must not be blank" }
        val path = "conversations/$conversationId"
        db.collection("conversations").document(conversationId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfStillSignedIn(error, OperationType.GET, path, uid)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        require(conversationId.isNotBlank()) { "Conversation ID must not be blank" }
        val path = "conversations/$conversationId/messages"
        db.collection("conversations").document(conversationId)
            .collection("messages")
            .whereArrayContains("participantIds", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logStreamErrorIfStillSignedIn(error, OperationType.LIST, path, uid)
                throw error
            }
            .collect { emit(it) }
    }

    fun observePublicReviews(): Flow<List<UserReview>> = flow {
        val uid = requireUserId()
        val path = "reviews"
        db.collection("reviews")
            .whereEqualTo("visibility", "PUBLIC")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(UserReview::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logStreamErrorIfStillSignedIn(error, OperationType.LIST, path, uid)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun ensureUserProfile(
        displayName: String,
        avatarUrl: String?,
    ): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().ifBlank { "Horizon" }.take(60)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "city" to "Riyad",
                    "avatarUrl" to avatarUrl?.take(500)?.takeIf { it.isNotBlank() },
                    "profileCompleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        displayName: String,
        city: String,
        bio: String,
    ): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim()
            val cleanCity = city.trim()
            val cleanBio = bio.trim()
            require(cleanName.length in 1..60) { "الاسم يجب أن يكون بين 1 و 60 حرفاً" }
            require(cleanCity.length <= 50) { "اسم المدينة طويل جداً" }
            require(cleanBio.length <= 250) { "النبذة يجب ألا تتجاوز 250 حرفاً" }

            val updates = mapOf(
                "displayName" to cleanName,
                "city" to cleanCity,
                "bio" to cleanBio,
                "profileCompleted" to true,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createListing(
        sellerName: String,
        title: String,
        description: String,
        price: Double,
        category: ListingCategory,
        condition: ListingCondition,
        offerType: ListingOfferType = ListingOfferType.SALE,
        exchangeWanted: String = "",
        city: String,
        imageData: String?,
    ): Result<String> {
        var path = "listings"
        return try {
            val uid = requireUserId()
            val cleanSeller = sellerName.trim().ifBlank { "Horizon" }.take(60)
            val cleanTitle = title.trim()
            val cleanDesc = description.trim()
            val cleanCity = city.trim()
            val cleanExchange = exchangeWanted.trim().take(150)

            require(cleanTitle.length in 2..80) { "عنوان المنتج يجب أن يكون بين 2 و 80 حرفاً" }
            require(cleanDesc.length in 5..1000) { "وصف المنتج يجب أن يكون 5 أحرف على الأقل" }
            require(price in 0.0..10_000_000.0) { "السعر غير صالح" }
            require(cleanCity.length in 2..50) { "يرجى تحديد المدينة بشكل صحيح" }
            if (!imageData.isNullOrBlank()) {
                require(imageData.length <= 350_000) { "حجم الصورة كبير جداً" }
            }

            val docRef = db.collection("listings").document()
            path = docRef.path
            val payload = mapOf(
                "sellerId" to uid,
                "sellerName" to cleanSeller,
                "title" to cleanTitle,
                "description" to cleanDesc,
                "price" to price,
                "currency" to "ر.س",
                "category" to category.name,
                "condition" to condition.name,
                "offerType" to offerType.name,
                "exchangeWanted" to cleanExchange.takeIf { it.isNotBlank() },
                "city" to cleanCity,
                "status" to ListingStatus.ACTIVE.name,
                "imageData" to imageData?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateListingStatus(listingId: String, status: ListingStatus): Result<Unit> {
        val path = "listings/$listingId"
        return try {
            requireUserId()
            require(listingId.isNotBlank()) { "معرف الإعلان مطلوب" }
            db.collection("listings").document(listingId).update(
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteListing(listingId: String): Result<Unit> {
        val path = "listings/$listingId"
        return try {
            requireUserId()
            require(listingId.isNotBlank()) { "معرف الإعلان مطلوب" }
            db.collection("listings").document(listingId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun startOrSendMessage(
        listing: Listing,
        buyerName: String,
        initialMessage: String,
    ): Result<String> {
        var path = "conversations"
        return try {
            val uid = requireUserId()
            require(listing.id.isNotBlank()) { "معرف المنتج مطلوب" }
            require(listing.sellerId != uid) { "لا يمكنك مراسلة نفسك على منتجك" }

            val convId = "${listing.id}_$uid"
            val convRef = db.collection("conversations").document(convId)
            path = convRef.path

            val cleanBuyer = buyerName.trim().ifBlank { "مشتري" }.take(60)
            val cleanSeller = listing.sellerName.trim().ifBlank { "بائع" }.take(60)
            val cleanText = initialMessage.trim().take(1000)
            val existingConv = convRef.get().await()

            if (!existingConv.exists()) {
                val preview = cleanText.ifBlank { "مرحباً، أود الاستفسار عن ${listing.title}" }.take(500)
                val batch = db.batch()
                val convPayload = mapOf(
                    "listingId" to listing.id,
                    "listingTitle" to listing.title.take(100).ifBlank { "منتج" },
                    "listingPrice" to listing.price,
                    "listingCity" to listing.city.take(50).ifBlank { "الرياض" },
                    "buyerId" to uid,
                    "buyerName" to cleanBuyer,
                    "sellerId" to listing.sellerId,
                    "sellerName" to cleanSeller,
                    "participantIds" to listOf(uid, listing.sellerId),
                    "lastMessage" to preview,
                    "lastSenderId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                batch.set(convRef, convPayload)

                val msgRef = convRef.collection("messages").document()
                val msgPayload = mapOf(
                    "conversationId" to convId,
                    "senderId" to uid,
                    "senderName" to cleanBuyer,
                    "participantIds" to listOf(uid, listing.sellerId),
                    "text" to preview,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                batch.set(msgRef, msgPayload)
                batch.commit().await()
            } else if (cleanText.isNotBlank()) {
                val batch = db.batch()
                val msgRef = convRef.collection("messages").document()
                batch.set(
                    msgRef,
                    mapOf(
                        "conversationId" to convId,
                        "senderId" to uid,
                        "senderName" to cleanBuyer,
                        "participantIds" to listOf(uid, listing.sellerId),
                        "text" to cleanText,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
                batch.update(
                    convRef,
                    mapOf(
                        "lastMessage" to cleanText.take(500),
                        "lastSenderId" to uid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                batch.commit().await()
            }

            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessageToConversation(
        conversation: Conversation,
        senderName: String,
        text: String,
    ): Result<Unit> {
        val path = "conversations/${conversation.id}/messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim()
            require(cleanText.length in 1..1000) { "الرسالة يجب أن تكون بين 1 و 1000 حرف" }
            require(uid in conversation.participantIds) { "غير مصرح بالمشاركة في هذه المحادثة" }

            val cleanSender = senderName.trim().ifBlank { "مستخدم" }.take(60)
            val convRef = db.collection("conversations").document(conversation.id)
            val msgRef = convRef.collection("messages").document()

            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "conversationId" to conversation.id,
                    "senderId" to uid,
                    "senderName" to cleanSender,
                    "participantIds" to conversation.participantIds,
                    "text" to cleanText,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                convRef,
                mapOf(
                    "lastMessage" to cleanText.take(500),
                    "lastSenderId" to uid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun submitReview(
        targetUserId: String,
        reviewerName: String,
        rating: Int,
        comment: String,
    ): Result<Unit> {
        var path = "reviews"
        return try {
            val uid = requireUserId()
            require(targetUserId.isNotBlank() && targetUserId != uid) { "لا يمكنك تقييم حسابك الشخصي" }
            require(rating in 1..5) { "التقييم يجب أن يكون من 1 إلى 5 نجوم" }
            val cleanComment = comment.trim()
            require(cleanComment.length <= 300) { "التعليق يجب ألا يتجاوز 300 حرف" }

            val cleanReviewer = reviewerName.trim().ifBlank { "مستخدم" }.take(60)
            val reviewId = "${uid}_${targetUserId}"
            val docRef = db.collection("reviews").document(reviewId)
            path = docRef.path
            val existing = docRef.get().await()

            if (!existing.exists()) {
                val payload = mapOf(
                    "reviewerId" to uid,
                    "reviewerName" to cleanReviewer,
                    "targetUserId" to targetUserId,
                    "rating" to rating.toLong(),
                    "comment" to cleanComment.takeIf { it.isNotBlank() },
                    "visibility" to "PUBLIC",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "rating" to rating.toLong(),
                    "comment" to cleanComment,
                    "reviewerName" to cleanReviewer,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfStillSignedIn(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
