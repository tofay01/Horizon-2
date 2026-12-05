package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.ImageUtils
import com.example.model.ListingCategory
import com.example.model.ListingCondition
import com.example.model.ListingOfferType
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.localizedLabel
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PublishListingScreen(
    defaultCity: String,
    onPublish: suspend (
        title: String,
        description: String,
        price: Double,
        category: ListingCategory,
        condition: ListingCondition,
        offerType: ListingOfferType,
        exchangeWanted: String,
        city: String,
        imageData: String?,
    ) -> Result<String>,
    onPublishedSuccess: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current

    var title by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var exchangeWanted by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var city by remember(defaultCity, strings.defaultCity) {
        mutableStateOf(defaultCity.ifBlank { strings.defaultCity })
    }
    var selectedOfferType by remember { mutableStateOf(ListingOfferType.SALE) }
    var selectedCategory by remember { mutableStateOf(ListingCategory.FURNITURE) }
    var selectedCondition by remember { mutableStateOf(ListingCondition.USED) }
    var encodedImage by remember { mutableStateOf<String?>(null) }
    var isCompressingImage by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val decodedPreview = remember(encodedImage) {
        encodedImage?.let { ImageUtils.decodeBase64Image(it) }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isCompressingImage = true
                val base64 = ImageUtils.encodeUriToBase64(context, uri)
                if (base64 != null) {
                    encodedImage = base64
                    validationError = null
                } else {
                    validationError = strings.imageProcessError
                }
                isCompressingImage = false
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                Text(
                    text = strings.publishHeader,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = strings.publishSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.large,
                    )
                    .clickable(enabled = !isCompressingImage) {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                    .testTag("pick_product_photo_button"),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isCompressingImage -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(strings.processingImage, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    decodedPreview != null -> {
                        Image(
                            bitmap = decodedPreview,
                            contentDescription = strings.photoSelectedCd,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }

                    else -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = strings.tapAddPhoto,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = strings.tapAddPhoto,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = strings.photoPickerHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (decodedPreview != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(strings.changePhoto)
                    }
                    OutlinedButton(
                        onClick = { encodedImage = null },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.removePhoto)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.offerTypeLabel,
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ListingOfferType.entries.forEach { offer ->
                        FilterChip(
                            selected = selectedOfferType == offer,
                            onClick = { selectedOfferType = offer },
                            label = { Text(offer.localizedLabel(strings)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = offer.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.testTag("publish_offer_${offer.name}"),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 80) title = it },
                label = { Text(strings.productTitleLabel) },
                placeholder = { Text(strings.productTitleHint) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("listing_title_input"),
            )

            if (selectedOfferType == ListingOfferType.SALE || selectedOfferType == ListingOfferType.SALE_OR_EXCHANGE) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() || it == '.' }) {
                            priceText = input
                        }
                    },
                    label = { Text(strings.priceLabel) },
                    placeholder = { Text(strings.priceHint) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("listing_price_input"),
                )
            }

            if (selectedOfferType == ListingOfferType.EXCHANGE || selectedOfferType == ListingOfferType.SALE_OR_EXCHANGE) {
                OutlinedTextField(
                    value = exchangeWanted,
                    onValueChange = { if (it.length <= 150) exchangeWanted = it },
                    label = { Text(strings.exchangeWantedLabel) },
                    placeholder = { Text(strings.exchangeWantedHint) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("listing_exchange_wanted_input"),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.categoryLabel,
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ListingCategory.entries.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = {
                                selectedCategory = category
                                if (category == ListingCategory.SMALL_BUSINESS) {
                                    selectedCondition = ListingCondition.HANDMADE
                                }
                            },
                            label = { Text(category.localizedLabel(strings)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = category.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.testTag("publish_category_${category.name}"),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.conditionLabel,
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ListingCondition.entries.forEach { condition ->
                        FilterChip(
                            selected = selectedCondition == condition,
                            onClick = { selectedCondition = condition },
                            label = { Text(condition.localizedLabel(strings)) },
                            modifier = Modifier.testTag("publish_condition_${condition.name}"),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = city,
                    onValueChange = { if (it.length <= 50) city = it },
                    label = { Text(strings.cityLabel) },
                    placeholder = { Text(strings.cityHint) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("listing_city_input"),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    strings.presetCities.take(6).forEach { preset ->
                        FilterChip(
                            selected = city.trim() == preset,
                            onClick = { city = preset },
                            label = { Text(preset) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { if (it.length <= 1000) description = it },
                label = { Text(strings.descriptionLabel) },
                placeholder = { Text(strings.descriptionHint) },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("listing_description_input"),
            )

            if (validationError != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = validationError ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cleanDesc = description.trim()
                    val cleanCity = city.trim()
                    val cleanExchange = exchangeWanted.trim()
                    val needsPrice = selectedOfferType == ListingOfferType.SALE
                    val parsedPrice = when (selectedOfferType) {
                        ListingOfferType.EXCHANGE, ListingOfferType.FREE -> 0.0
                        ListingOfferType.SALE_OR_EXCHANGE -> priceText.trim().ifBlank { "0" }.toDoubleOrNull()
                        ListingOfferType.SALE -> priceText.toDoubleOrNull()
                    }

                    validationError = when {
                        cleanTitle.length < 2 -> strings.validationTitle
                        parsedPrice == null || parsedPrice < 0.0 || (needsPrice && parsedPrice <= 0.0) -> strings.validationPrice
                        cleanCity.length < 2 -> strings.validationCity
                        cleanDesc.length < 5 -> strings.validationDescription
                        else -> null
                    }
                    if (validationError != null || parsedPrice == null) return@Button

                    isSubmitting = true
                    scope.launch {
                        val result = onPublish(
                            cleanTitle,
                            cleanDesc,
                            parsedPrice,
                            selectedCategory,
                            selectedCondition,
                            selectedOfferType,
                            cleanExchange,
                            cleanCity,
                            encodedImage,
                        )
                        isSubmitting = false
                        result.onSuccess { newId ->
                            title = ""
                            priceText = ""
                            exchangeWanted = ""
                            description = ""
                            encodedImage = null
                            onPublishedSuccess(newId)
                        }.onFailure { err ->
                            validationError = err.localizedMessage ?: strings.publishFailed
                        }
                    }
                },
                enabled = !isSubmitting && !isCompressingImage,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .testTag("publish_listing_button"),
                shape = RoundedCornerShape(16.dp),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.publishButton,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
