package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PriceListItemEntity
import com.example.data.QuotationItemEntity
import com.example.data.QuotationStatus
import com.example.ui.EditorUiState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.FloorPlanPhotoCard
import com.example.ui.components.LabeledFormSection
import com.example.ui.components.QuoteNumberBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPickerPill
import com.example.ui.components.adaptiveHorizontalPadding
import com.example.ui.components.rememberIsImeVisible
import com.example.ui.theme.MonoAmountLarge
import com.example.ui.theme.MonoAmountMedium
import com.example.ui.theme.MonoAmountSmall
import com.example.util.Formatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuotationEditorScreen(
    state: EditorUiState,
    priceList: List<PriceListItemEntity>,
    onBack: () -> Unit,
    onCustomerNameChange: (String) -> Unit,
    onCustomerPhoneChange: (String) -> Unit,
    onCustomerAddressChange: (String) -> Unit,
    onIssueDateChange: (Long) -> Unit,
    onValidUntilChange: (Long) -> Unit,
    onStatusChange: (QuotationStatus) -> Unit,
    onDiscountChange: (String) -> Unit,
    onTransportChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onQuickAddItem: (PriceListItemEntity) -> Unit,
    onSaveLineItem: (Int?, String, String, Double, String, Double, Boolean) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onAdjustQty: (Int, Double) -> Unit,
    onSaveQuote: (openPreviewAfter: Boolean) -> Unit,
    onDeleteQuote: (() -> Unit)?
) {
    BackHandler(onBack = onBack)

    var showItemSheet by remember { mutableStateOf(false) }
    var editingItemIndex by remember { mutableStateOf<Int?>(null) }
    var showIssueDatePicker by remember { mutableStateOf(false) }
    var showValidDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (state.isEditingExisting) "Edit Quote" else "New Quote",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        QuoteNumberBadge(quoteNumber = state.quoteNumber)
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (onDeleteQuote != null) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("editor_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete quotation",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            EditorBottomActionBar(
                grandTotal = state.grandTotal,
                onPreviewClick = { onSaveQuote(true) },
                onSaveClick = { onSaveQuote(false) }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            val horizontalPadding = adaptiveHorizontalPadding(maxWidth)
            val isNarrow = maxWidth < 380.dp

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 880.dp),
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = 8.dp,
                    bottom = 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Status + Dates Card
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Quotation Status",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                StatusPickerPill(
                                    status = state.status,
                                    onStatusSelected = onStatusChange,
                                    modifier = Modifier.testTag("editor_status_picker")
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            if (isNarrow) {
                                DateSelectorButton(
                                    label = "Date",
                                    value = Formatters.date(state.issueDateMillis),
                                    onClick = { showIssueDatePicker = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("editor_issue_date_button")
                                )
                                DateSelectorButton(
                                    label = "Valid Until",
                                    value = Formatters.date(state.validUntilMillis),
                                    onClick = { showValidDatePicker = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("editor_valid_date_button")
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    DateSelectorButton(
                                        label = "Date",
                                        value = Formatters.date(state.issueDateMillis),
                                        onClick = { showIssueDatePicker = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("editor_issue_date_button")
                                    )
                                    DateSelectorButton(
                                        label = "Valid Until",
                                        value = Formatters.date(state.validUntilMillis),
                                        onClick = { showValidDatePicker = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("editor_valid_date_button")
                                    )
                                }
                            }
                        }
                    }
                }

                // Attached Floor Plan Photo (when created from Floor Plan estimator)
                if (!state.floorPlanPhotoPath.isNullOrBlank()) {
                    item {
                        FloorPlanPhotoCard(
                            photoPath = state.floorPlanPhotoPath,
                            title = "Attached Floor Plan Photo",
                            subtitle = "Saved with this quotation • tap to inspect"
                        )
                    }
                }

                // Customer Details Card
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SectionHeader(title = "Customer Details")
                            LabeledFormSection(label = "Customer / Company name", required = true) {
                                OutlinedTextField(
                                    value = state.customerName,
                                    onValueChange = onCustomerNameChange,
                                    leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                                    isError = state.customerNameError != null,
                                    supportingText = state.customerNameError?.let { { Text(it) } },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("editor_customer_name_input")
                                )
                            }
                            LabeledFormSection(label = "Phone / WhatsApp number") {
                                OutlinedTextField(
                                    value = state.customerPhone,
                                    onValueChange = onCustomerPhoneChange,
                                    placeholder = { Text("e.g. +263 77 123 4567") },
                                    leadingIcon = { Icon(Icons.Outlined.Phone, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("editor_customer_phone_input")
                                )
                            }
                            LabeledFormSection(label = "Address / Location") {
                                OutlinedTextField(
                                    value = state.customerAddress,
                                    onValueChange = onCustomerAddressChange,
                                    placeholder = { Text("e.g. Stand 42, Ruwa / Harare") },
                                    leadingIcon = { Icon(Icons.Outlined.LocationOn, contentDescription = null) },
                                    singleLine = false,
                                    maxLines = 3,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("editor_customer_address_input")
                                )
                            }
                        }
                    }
                }

                // Quick-Add Strip from Saved Price List
                if (priceList.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader(
                                title = "Quick-Add Materials",
                                subtitle = "Tap to add directly from your price list"
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(priceList.take(10), key = { "qa_${it.id}" }) { pItem ->
                                    Surface(
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable { onQuickAddItem(pItem) }
                                            .testTag("editor_quick_chip_${pItem.id}"),
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = pItem.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = Formatters.money(pItem.defaultPrice),
                                                style = MonoAmountSmall,
                                                color = MaterialTheme.colorScheme.secondary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Line Items Section
                item {
                    SectionHeader(
                        title = "Line Items (${state.items.size})",
                        trailing = {
                            Button(
                                onClick = {
                                    editingItemIndex = null
                                    showItemSheet = true
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("editor_add_item_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                )
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Item")
                            }
                        }
                    )
                }

                if (state.items.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingItemIndex = null
                                    showItemSheet = true
                                },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "No items added yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tap Quick-Add above or Add Item to include sand, bricks, IBR sheets, boards, or carpentry work.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(state.items.size) { index ->
                        val item = state.items[index]
                        EditorLineItemCard(
                            item = item,
                            onEdit = {
                                editingItemIndex = index
                                showItemSheet = true
                            },
                            onRemove = { onRemoveItem(index) },
                            onDecrement = { onAdjustQty(index, -1.0) },
                            onIncrement = { onAdjustQty(index, 1.0) }
                        )
                    }
                }

                // Totals & Adjustments Card
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SectionHeader(title = "Totals (USD)")

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Subtotal",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = Formatters.money(state.subtotal),
                                    style = MonoAmountMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            val discountField: @Composable (Modifier) -> Unit = { mod ->
                                LabeledFormSection(label = "Discount (USD)", modifier = mod) {
                                    OutlinedTextField(
                                        value = state.discountText,
                                        onValueChange = onDiscountChange,
                                        prefix = { Text("$") },
                                        placeholder = { Text("0.00") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .testTag("editor_discount_input")
                                    )
                                }
                            }
                            val transportField: @Composable (Modifier) -> Unit = { mod ->
                                LabeledFormSection(label = "Transport / Delivery", modifier = mod) {
                                    OutlinedTextField(
                                        value = state.transportText,
                                        onValueChange = onTransportChange,
                                        leadingIcon = {
                                            Icon(
                                                Icons.Outlined.LocalShipping,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        prefix = { Text("$") },
                                        placeholder = { Text("0.00") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .testTag("editor_transport_input")
                                    )
                                }
                            }

                            if (isNarrow) {
                                discountField(Modifier.fillMaxWidth())
                                transportField(Modifier.fillMaxWidth())
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    discountField(Modifier.weight(1f))
                                    transportField(Modifier.weight(1f))
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Grand Total",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = Formatters.money(state.grandTotal),
                                    style = MonoAmountLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Notes & Terms Card
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SectionHeader(title = "Notes & Terms")
                            OutlinedTextField(
                                value = state.notesAndTerms,
                                onValueChange = onNotesChange,
                                placeholder = { Text("Payment terms, deposit, delivery note…") },
                                minLines = 3,
                                maxLines = 6,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_notes_input")
                            )
                        }
                    }
                }
            }
        }
    }

    if (showItemSheet) {
        AddEditItemSheet(
            priceList = priceList,
            initialItem = editingItemIndex?.let { state.items.getOrNull(it) },
            onDismiss = { showItemSheet = false },
            onQuickAdd = { pItem ->
                onQuickAddItem(pItem)
            },
            onSaveItem = { desc, cat, qty, unit, price, saveToList ->
                onSaveLineItem(editingItemIndex, desc, cat, qty, unit, price, saveToList)
            }
        )
    }

    if (showIssueDatePicker) {
        SimpleDatePickerModal(
            initialMillis = state.issueDateMillis,
            onDateSelected = {
                onIssueDateChange(it)
                showIssueDatePicker = false
            },
            onDismiss = { showIssueDatePicker = false }
        )
    }

    if (showValidDatePicker) {
        SimpleDatePickerModal(
            initialMillis = state.validUntilMillis,
            onDateSelected = {
                onValidUntilChange(it)
                showValidDatePicker = false
            },
            onDismiss = { showValidDatePicker = false }
        )
    }

    if (showDeleteConfirm && onDeleteQuote != null) {
        ConfirmDeleteDialog(
            title = "Delete ${state.quoteNumber}?",
            message = "This will permanently delete this quotation from your device.",
            onConfirm = {
                showDeleteConfirm = false
                onDeleteQuote()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
private fun DateSelectorButton(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 54.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.CalendarToday,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorLineItemCard(
    item: QuotationItemEntity,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${item.category} • ${Formatters.money(item.unitPrice)} / ${item.unit}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Formatters.money(item.lineTotal),
                    style = MonoAmountMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                // Stepper with 48.dp touch targets
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDecrement) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Decrease quantity",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "${Formatters.quantity(item.quantity)} ${item.unit}",
                            style = MonoAmountSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        IconButton(onClick = onIncrement) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Increase quantity",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit item",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onRemove) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Remove item",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorBottomActionBar(
    grandTotal: Double,
    onPreviewClick: () -> Unit,
    onSaveClick: () -> Unit
) {
    val isImeVisible = rememberIsImeVisible()
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = if (isImeVisible) 8.dp else 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.padding(end = 8.dp)) {
                    Text(
                        text = "TOTAL USD",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.money(grandTotal),
                        style = MonoAmountMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onPreviewClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("editor_preview_button"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Preview", maxLines = 1)
                    }
                    Button(
                        onClick = onSaveClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("editor_save_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp)
                    ) {
                        Text("Save", maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimpleDatePickerModal(
    initialMillis: Long,
    onDateSelected: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let(onDateSelected) ?: onDismiss()
            }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = state)
    }
}
