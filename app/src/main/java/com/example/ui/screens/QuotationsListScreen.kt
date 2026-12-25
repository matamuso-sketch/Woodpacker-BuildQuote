package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.util.QuotationDocumentGenerator
import com.example.util.ShareHelper
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import com.example.R
import com.example.data.BusinessSettingsEntity
import com.example.data.QuotationStatus
import com.example.data.QuotationWithItems
import com.example.data.SyncState
import com.example.ui.QuoteListSummary
import com.example.ui.components.BusinessLogoThumbnail
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.MadeWithWoodPackerFooter
import com.example.ui.components.QuoteNumberBadge
import com.example.ui.components.StatusPickerPill
import com.example.ui.components.SyncStatusPill
import com.example.ui.components.adaptiveHorizontalPadding
import com.example.ui.theme.MonoAmountLarge
import com.example.ui.theme.MonoAmountMedium
import com.example.ui.theme.SlateTimber
import com.example.ui.theme.SlateTimberDeep
import com.example.ui.theme.TerracottaBright
import com.example.util.Formatters

@Composable
fun QuotationsListScreen(
    quotations: List<QuotationWithItems>,
    totalCountInDb: Int,
    summary: QuoteListSummary,
    settings: BusinessSettingsEntity,
    isOnline: Boolean,
    isGuestMode: Boolean,
    syncState: SyncState,
    pendingSyncCount: Int,
    onSyncPillClick: () -> Unit,
    searchQuery: String,
    selectedStatus: QuotationStatus?,
    onSearchChange: (String) -> Unit,
    onStatusFilterChange: (QuotationStatus?) -> Unit,
    onNewQuotation: () -> Unit,
    onOpenFloorPlan: () -> Unit,
    onOpenPreview: (Long) -> Unit,
    onEditQuotation: (Long) -> Unit,
    onDuplicateQuotation: (QuotationWithItems) -> Unit,
    onDeleteQuotation: (QuotationWithItems) -> Unit,
    onUpdateStatus: (Long, QuotationStatus) -> Unit,
    onAfterShare: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDelete by remember { mutableStateOf<QuotationWithItems?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPadding = adaptiveHorizontalPadding(maxWidth)
        val useTwoColumns = maxWidth >= 820.dp
        val isCompactWidth = maxWidth < 380.dp
        val isShortHeight = maxHeight < 680.dp
        val isCompact = isCompactWidth || isShortHeight
        val hasFab = quotations.isNotEmpty()
        val itemHorizontalPadding = Modifier.padding(horizontal = horizontalPadding)

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1040.dp),
            contentPadding = PaddingValues(
                top = if (isCompact) 12.dp else 16.dp,
                bottom = if (hasFab) 104.dp else 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 10.dp else 12.dp)
        ) {
            // Branded Top Summary Header (USER's own business identity)
            item {
                Box(modifier = itemHorizontalPadding) {
                    DashboardHeaderCard(
                        settings = settings,
                        summary = summary,
                        isOnline = isOnline,
                        isGuestMode = isGuestMode,
                        syncState = syncState,
                        pendingSyncCount = pendingSyncCount,
                        isCompactWidth = isCompactWidth,
                        onSyncPillClick = onSyncPillClick
                    )
                }
            }

            // Quote from Floor Plan Photo quick action button
            item {
                Button(
                    onClick = onOpenFloorPlan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(itemHorizontalPadding)
                        .heightIn(min = 52.dp)
                        .testTag("home_floor_plan_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Quote from Floor Plan",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Search Bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(itemHorizontalPadding)
                        .testTag("quotes_search_input"),
                    placeholder = {
                        Text(
                            text = "Search customer or Q-number…",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Search quotations",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.testTag("quotes_search_clear")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    )
                )
            }

            // Status Filter Chips (edge-to-edge horizontal scroll so last chip is never cut off)
            item {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(
                        start = horizontalPadding,
                        end = horizontalPadding,
                        top = 2.dp,
                        bottom = 2.dp
                    )
                ) {
                    item {
                        FilterChip(
                            selected = selectedStatus == null,
                            onClick = { onStatusFilterChange(null) },
                            label = { Text("All ($totalCountInDb)", maxLines = 1) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("filter_status_all"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                    items(QuotationStatus.entries) { status ->
                        FilterChip(
                            selected = selectedStatus == status,
                            onClick = {
                                onStatusFilterChange(if (selectedStatus == status) null else status)
                            },
                            label = { Text(status.label, maxLines = 1) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("filter_status_${status.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                            )
                        )
                    }
                }
            }

            // Empty State vs Quotation Cards
            if (quotations.isEmpty()) {
                item {
                    AnimatedVisibility(visible = true, enter = fadeIn(), exit = fadeOut()) {
                        Box(modifier = itemHorizontalPadding) {
                            EmptyQuotesCard(
                                isFiltered = totalCountInDb > 0,
                                isCompact = isCompact,
                                onClearFilters = {
                                    onSearchChange("")
                                    onStatusFilterChange(null)
                                },
                                onCreateFirst = onNewQuotation
                            )
                        }
                    }
                }
            } else if (useTwoColumns) {
                items(quotations.chunked(2), key = { row -> row.joinToString("_") { it.quotation.id.toString() } }) { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(itemHorizontalPadding),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { qwi ->
                            Box(modifier = Modifier.weight(1f)) {
                                QuotationListCard(
                                    item = qwi,
                                    onOpenPreview = { onOpenPreview(qwi.quotation.id) },
                                    onEdit = { onEditQuotation(qwi.quotation.id) },
                                    onDuplicate = { onDuplicateQuotation(qwi) },
                                    onSharePdfWhatsApp = {
                                        scope.launch {
                                            try {
                                                val pdf = QuotationDocumentGenerator.generatePdfToCache(context, qwi, settings)
                                                val msg = ShareHelper.shareFile(
                                                    context = context,
                                                    file = pdf,
                                                    mimeType = "application/pdf",
                                                    quotation = qwi,
                                                    preferWhatsApp = true,
                                                    businessName = settings.businessName
                                                )
                                                onMessage(msg)
                                                onAfterShare()
                                            } catch (_: Exception) {
                                                onMessage("Could not generate PDF")
                                            }
                                        }
                                    },
                                    onRequestDelete = { pendingDelete = qwi },
                                    onUpdateStatus = { status -> onUpdateStatus(qwi.quotation.id, status) }
                                )
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                items(quotations, key = { it.quotation.id }) { qwi ->
                    Box(modifier = itemHorizontalPadding) {
                        QuotationListCard(
                            item = qwi,
                            onOpenPreview = { onOpenPreview(qwi.quotation.id) },
                            onEdit = { onEditQuotation(qwi.quotation.id) },
                            onDuplicate = { onDuplicateQuotation(qwi) },
                            onSharePdfWhatsApp = {
                                scope.launch {
                                    try {
                                        val pdf = QuotationDocumentGenerator.generatePdfToCache(context, qwi, settings)
                                        val msg = ShareHelper.shareFile(
                                            context = context,
                                            file = pdf,
                                            mimeType = "application/pdf",
                                            quotation = qwi,
                                            preferWhatsApp = true,
                                            businessName = settings.businessName
                                        )
                                        onMessage(msg)
                                        onAfterShare()
                                    } catch (_: Exception) {
                                        onMessage("Could not generate PDF")
                                    }
                                }
                            },
                            onRequestDelete = { pendingDelete = qwi },
                            onUpdateStatus = { status -> onUpdateStatus(qwi.quotation.id, status) }
                        )
                    }
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(itemHorizontalPadding)
                        .padding(top = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    MadeWithWoodPackerFooter()
                }
            }
        }
    }

    pendingDelete?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete ${target.quotation.quoteNumber}?",
            message = "This will permanently remove the quotation for ${target.quotation.customerName.ifBlank { "this customer" }} from this device.",
            onConfirm = {
                onDeleteQuotation(target)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashboardHeaderCard(
    settings: BusinessSettingsEntity,
    summary: QuoteListSummary,
    isOnline: Boolean,
    isGuestMode: Boolean,
    syncState: SyncState,
    pendingSyncCount: Int,
    isCompactWidth: Boolean,
    onSyncPillClick: () -> Unit
) {
    val gradient = Brush.linearGradient(
        colors = listOf(SlateTimberDeep, SlateTimber)
    )
    val cardPadding = if (isCompactWidth) 14.dp else 18.dp
    val logoSize = if (isCompactWidth) 40.dp else 46.dp
    val acceptedStyle = if (isCompactWidth) MonoAmountMedium else MonoAmountLarge

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(cardPadding)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(if (isCompactWidth) 10.dp else 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BusinessLogoThumbnail(
                        logoPath = settings.logoPath,
                        businessName = settings.businessName,
                        size = logoSize
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = settings.businessName.ifBlank { "My Business" },
                            style = if (isCompactWidth) {
                                MaterialTheme.typography.titleMedium
                            } else {
                                MaterialTheme.typography.titleLarge
                            },
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2,
                            softWrap = true,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildList {
                                add(settings.currency.ifBlank { "USD" })
                                if (settings.address.isNotBlank()) add(settings.address)
                            }.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 2,
                            softWrap = true,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = TerracottaBright.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, TerracottaBright.copy(alpha = 0.58f))
                    ) {
                        Text(
                            text = settings.currency.ifBlank { "USD" },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFDE68A),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                SyncStatusPill(
                    isOnline = isOnline,
                    isGuestMode = isGuestMode,
                    syncState = syncState,
                    pendingCount = pendingSyncCount,
                    onClick = onSyncPillClick,
                    modifier = Modifier.testTag("home_sync_status_pill")
                )

                // Accent strip
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.12f))
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column {
                        Text(
                            text = "ACCEPTED VALUE",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = Formatters.money(summary.acceptedUsd),
                            style = acceptedStyle,
                            color = Color(0xFF86EFAC),
                            softWrap = true,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column {
                        Text(
                            text = "TOTAL QUOTED",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = Formatters.money(summary.totalQuotedUsd),
                            style = MonoAmountMedium,
                            color = Color.White,
                            softWrap = true,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${summary.draftOrSentCount} open • ${summary.totalCount} total",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f),
                            softWrap = true
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuotationListCard(
    item: QuotationWithItems,
    onOpenPreview: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onSharePdfWhatsApp: () -> Unit,
    onRequestDelete: () -> Unit,
    onUpdateStatus: (QuotationStatus) -> Unit
) {
    val q = item.quotation
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quote_card_${q.quoteNumber}")
            .clickable(onClick = onOpenPreview),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    QuoteNumberBadge(quoteNumber = q.quoteNumber)
                    StatusPickerPill(
                        status = item.statusEnum,
                        onStatusSelected = onUpdateStatus
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("quote_menu_${q.quoteNumber}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Quotation actions",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Preview A4") },
                            leadingIcon = { Icon(Icons.Outlined.Visibility, contentDescription = null) },
                            onClick = { menuExpanded = false; onOpenPreview() }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                            onClick = { menuExpanded = false; onEdit() }
                        )
                        DropdownMenuItem(
                            text = { Text("Share PDF (WhatsApp)") },
                            leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                            onClick = { menuExpanded = false; onSharePdfWhatsApp() }
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate") },
                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                            onClick = { menuExpanded = false; onDuplicate() }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Delete",
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = { menuExpanded = false; onRequestDelete() }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = q.customerName.ifBlank { "Walk-in Customer" },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarToday,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = Formatters.date(q.issueDateMillis),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (q.customerAddress.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = q.customerAddress,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.money(item.grandTotal),
                        style = MonoAmountMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${item.items.size} item${if (item.items.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyQuotesCard(
    isFiltered: Boolean,
    isCompact: Boolean,
    onClearFilters: () -> Unit,
    onCreateFirst: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_quotes_1798140021968)
    } else {
        null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (isCompact) 16.dp else 24.dp,
                    vertical = if (isCompact) 18.dp else 24.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 10.dp else 12.dp)
        ) {
            if (!isFiltered) {
                AsyncImage(
                    model = R.drawable.img_empty_quotes_1798140021968,
                    contentDescription = "Quotation sheets illustration",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .widthIn(max = if (isCompact) 148.dp else 216.dp)
                        .fillMaxWidth(if (isCompact) 0.52f else 0.68f)
                        .aspectRatio(if (isCompact) 16f / 10f else 4f / 3f)
                        .clip(RoundedCornerShape(14.dp))
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.ReceiptLong,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(if (isCompact) 40.dp else 48.dp)
                )
            }
            Text(
                text = if (isFiltered) "No matching quotations" else "Ready for your first quote",
                style = if (isCompact) {
                    MaterialTheme.typography.titleMedium
                } else {
                    MaterialTheme.typography.titleLarge
                },
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                softWrap = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = if (isFiltered) {
                    "Try a different customer name, Q-number, or status filter."
                } else {
                    "Create, save and share professional quotations for carpentry, roofing, ceiling, building materials and coffins."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                softWrap = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(2.dp))
            if (isFiltered) {
                Button(
                    onClick = onClearFilters,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("empty_clear_filters_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Clear filters", textAlign = TextAlign.Center)
                }
            } else {
                Button(
                    onClick = onCreateFirst,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("empty_new_quote_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Create First Quotation",
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
