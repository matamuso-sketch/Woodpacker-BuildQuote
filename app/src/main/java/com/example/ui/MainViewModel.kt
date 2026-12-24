package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.BusinessSettingsEntity
import com.example.data.PriceListItemEntity
import com.example.data.QuotationConstants
import com.example.data.QuotationEntity
import com.example.data.QuotationItemEntity
import com.example.data.QuotationRepository
import com.example.data.QuotationStatus
import com.example.data.QuotationWithItems
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainTab(val label: String) {
    QUOTES("Quotes"),
    PRICE_LIST("Price List"),
    SETTINGS("Settings")
}

sealed interface AppScreen {
    data object Tabs : AppScreen
    data class Editor(val quotationId: Long?) : AppScreen
    data class Preview(val quotationId: Long) : AppScreen
}

data class QuoteListSummary(
    val totalCount: Int = 0,
    val totalQuotedUsd: Double = 0.0,
    val acceptedUsd: Double = 0.0,
    val draftOrSentCount: Int = 0
)

data class EditorUiState(
    val isLoaded: Boolean = false,
    val quotationId: Long = 0L,
    val quoteNumber: String = "Q-001",
    val issueDateMillis: Long = System.currentTimeMillis(),
    val validUntilMillis: Long = System.currentTimeMillis() + 14 * 86_400_000L,
    val customerName: String = "",
    val customerPhone: String = "",
    val customerAddress: String = "",
    val status: QuotationStatus = QuotationStatus.DRAFT,
    val items: List<QuotationItemEntity> = emptyList(),
    val discountText: String = "",
    val transportText: String = "",
    val notesAndTerms: String = QuotationConstants.DEFAULT_TERMS,
    val customerNameError: String? = null
) {
    val subtotal: Double
        get() = items.sumOf { it.lineTotal }

    val discountValue: Double
        get() = discountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val transportValue: Double
        get() = transportText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val grandTotal: Double
        get() = (subtotal - discountValue + transportValue).coerceAtLeast(0.0)

    val isEditingExisting: Boolean
        get() = quotationId != 0L
}

class MainViewModel(private val repository: QuotationRepository) : ViewModel() {

    private val _selectedTab = MutableStateFlow(MainTab.QUOTES)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _backStack = MutableStateFlow<List<AppScreen>>(listOf(AppScreen.Tabs))
    val currentScreen: StateFlow<AppScreen> = _backStack
        .combine(_selectedTab) { stack, _ -> stack.lastOrNull() ?: AppScreen.Tabs }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppScreen.Tabs)

    val canNavigateBack: StateFlow<Boolean> = _backStack
        .combine(_selectedTab) { stack, _ -> stack.size > 1 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    // Search & Filters
    private val _quoteSearchQuery = MutableStateFlow("")
    val quoteSearchQuery: StateFlow<String> = _quoteSearchQuery.asStateFlow()

    private val _selectedStatusFilter = MutableStateFlow<QuotationStatus?>(null)
    val selectedStatusFilter: StateFlow<QuotationStatus?> = _selectedStatusFilter.asStateFlow()

    private val _priceSearchQuery = MutableStateFlow("")
    val priceSearchQuery: StateFlow<String> = _priceSearchQuery.asStateFlow()

    private val _selectedPriceCategory = MutableStateFlow<String?>(null)
    val selectedPriceCategory: StateFlow<String?> = _selectedPriceCategory.asStateFlow()

    // Reactive DB streams
    val allQuotations: StateFlow<List<QuotationWithItems>> = repository.allQuotations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredQuotations: StateFlow<List<QuotationWithItems>> = combine(
        repository.allQuotations,
        _quoteSearchQuery,
        _selectedStatusFilter
    ) { quotes, query, statusFilter ->
        val trimmed = query.trim().lowercase()
        quotes.filter { qwi ->
            val matchesStatus = statusFilter == null || qwi.statusEnum == statusFilter
            val matchesQuery = trimmed.isEmpty() ||
                qwi.quotation.quoteNumber.lowercase().contains(trimmed) ||
                qwi.quotation.customerName.lowercase().contains(trimmed) ||
                qwi.quotation.customerPhone.lowercase().contains(trimmed) ||
                qwi.quotation.customerAddress.lowercase().contains(trimmed)
            matchesStatus && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val summary: StateFlow<QuoteListSummary> = repository.allQuotations
        .combine(_selectedStatusFilter) { quotes, _ ->
            QuoteListSummary(
                totalCount = quotes.size,
                totalQuotedUsd = quotes.sumOf { it.grandTotal },
                acceptedUsd = quotes.filter { it.statusEnum == QuotationStatus.ACCEPTED }
                    .sumOf { it.grandTotal },
                draftOrSentCount = quotes.count {
                    it.statusEnum == QuotationStatus.DRAFT || it.statusEnum == QuotationStatus.SENT
                }
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), QuoteListSummary())

    val priceList: StateFlow<List<PriceListItemEntity>> = repository.priceList
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredPriceList: StateFlow<List<PriceListItemEntity>> = combine(
        repository.priceList,
        _priceSearchQuery,
        _selectedPriceCategory
    ) { list, query, category ->
        val trimmed = query.trim().lowercase()
        list.filter { item ->
            val matchesCategory = category == null || item.category == category
            val matchesQuery = trimmed.isEmpty() ||
                item.name.lowercase().contains(trimmed) ||
                item.category.lowercase().contains(trimmed) ||
                item.unit.lowercase().contains(trimmed)
            matchesCategory && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<BusinessSettingsEntity> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BusinessSettingsEntity())

    private val _editorState = MutableStateFlow(EditorUiState())
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
        _backStack.value = listOf(AppScreen.Tabs)
    }

    fun popBack() {
        _backStack.update { stack ->
            if (stack.size > 1) stack.dropLast(1) else listOf(AppScreen.Tabs)
        }
    }

    fun openNewQuotation() {
        viewModelScope.launch {
            val s = repository.getSettingsOnce()
            val now = System.currentTimeMillis()
            val validUntil = now + s.defaultValidityDays.coerceAtLeast(1) * 86_400_000L
            val nextNumber = repository.generateNextQuoteNumber()
            _editorState.value = EditorUiState(
                isLoaded = true,
                quotationId = 0L,
                quoteNumber = nextNumber,
                issueDateMillis = now,
                validUntilMillis = validUntil,
                customerName = "",
                customerPhone = "",
                customerAddress = "",
                status = QuotationStatus.DRAFT,
                items = emptyList(),
                discountText = "",
                transportText = "",
                notesAndTerms = s.defaultTerms
            )
            _backStack.update { it + AppScreen.Editor(null) }
        }
    }

    fun openEditQuotation(quotationId: Long) {
        viewModelScope.launch {
            val qwi = repository.getQuotationById(quotationId)
            if (qwi == null) {
                emitMessage("Quotation not found")
                return@launch
            }
            val q = qwi.quotation
            _editorState.value = EditorUiState(
                isLoaded = true,
                quotationId = q.id,
                quoteNumber = q.quoteNumber,
                issueDateMillis = q.issueDateMillis,
                validUntilMillis = q.validUntilMillis,
                customerName = q.customerName,
                customerPhone = q.customerPhone,
                customerAddress = q.customerAddress,
                status = qwi.statusEnum,
                items = qwi.sortedItems,
                discountText = if (q.discountAmount > 0.0) formatEditableNumber(q.discountAmount) else "",
                transportText = if (q.transportCost > 0.0) formatEditableNumber(q.transportCost) else "",
                notesAndTerms = q.notesAndTerms
            )
            _backStack.update { it + AppScreen.Editor(quotationId) }
        }
    }

    fun openPreview(quotationId: Long) {
        _backStack.update { stack ->
            // Avoid stacking duplicate previews
            if (stack.lastOrNull() == AppScreen.Preview(quotationId)) stack
            else stack + AppScreen.Preview(quotationId)
        }
    }

    // List filters
    fun setQuoteSearch(query: String) {
        _quoteSearchQuery.value = query
    }

    fun setStatusFilter(status: QuotationStatus?) {
        _selectedStatusFilter.value = status
    }

    fun setPriceSearch(query: String) {
        _priceSearchQuery.value = query
    }

    fun setPriceCategory(category: String?) {
        _selectedPriceCategory.value = category
    }

    // Quote actions
    fun updateQuotationStatus(id: Long, status: QuotationStatus) {
        viewModelScope.launch {
            repository.updateStatus(id, status)
            emitMessage("Marked as ${status.label}")
        }
    }

    fun duplicateQuotation(quotation: QuotationWithItems) {
        viewModelScope.launch {
            val newId = repository.duplicateQuotation(quotation)
            emitMessage("Duplicated ${quotation.quotation.quoteNumber}")
            openEditQuotation(newId)
        }
    }

    fun deleteQuotation(id: Long, quoteNumber: String, returnToTabs: Boolean = false) {
        viewModelScope.launch {
            repository.deleteQuotation(id)
            emitMessage("Deleted $quoteNumber")
            if (returnToTabs) {
                _backStack.value = listOf(AppScreen.Tabs)
            }
        }
    }

    // Editor mutations
    fun updateEditorCustomerName(value: String) {
        _editorState.update { it.copy(customerName = value, customerNameError = null) }
    }

    fun updateEditorCustomerPhone(value: String) {
        _editorState.update { it.copy(customerPhone = value) }
    }

    fun updateEditorCustomerAddress(value: String) {
        _editorState.update { it.copy(customerAddress = value) }
    }

    fun updateEditorIssueDate(millis: Long) {
        _editorState.update { state ->
            val adjustedValid = if (state.validUntilMillis < millis) {
                millis + 14 * 86_400_000L
            } else {
                state.validUntilMillis
            }
            state.copy(issueDateMillis = millis, validUntilMillis = adjustedValid)
        }
    }

    fun updateEditorValidUntil(millis: Long) {
        _editorState.update { it.copy(validUntilMillis = millis) }
    }

    fun updateEditorStatus(status: QuotationStatus) {
        _editorState.update { it.copy(status = status) }
    }

    fun updateEditorDiscount(text: String) {
        _editorState.update { it.copy(discountText = sanitizeDecimalInput(text)) }
    }

    fun updateEditorTransport(text: String) {
        _editorState.update { it.copy(transportText = sanitizeDecimalInput(text)) }
    }

    fun updateEditorNotes(text: String) {
        _editorState.update { it.copy(notesAndTerms = text) }
    }

    fun addOrUpdateEditorItem(
        editIndex: Int?,
        description: String,
        category: String,
        quantity: Double,
        unit: String,
        unitPrice: Double,
        saveToPriceList: Boolean
    ) {
        val cleanDesc = description.trim()
        if (cleanDesc.isEmpty()) return
        val newItem = QuotationItemEntity(
            description = cleanDesc,
            category = category,
            quantity = quantity.coerceAtLeast(0.01),
            unit = unit,
            unitPrice = unitPrice.coerceAtLeast(0.0),
            sortOrder = editIndex ?: _editorState.value.items.size
        )
        _editorState.update { state ->
            val mutable = state.items.toMutableList()
            if (editIndex != null && editIndex in mutable.indices) {
                mutable[editIndex] = newItem
            } else {
                mutable.add(newItem)
            }
            state.copy(items = mutable)
        }
        if (saveToPriceList) {
            viewModelScope.launch {
                repository.savePriceItem(
                    PriceListItemEntity(
                        name = cleanDesc,
                        category = category,
                        unit = unit,
                        defaultPrice = unitPrice.coerceAtLeast(0.0),
                        isPreloaded = false
                    )
                )
                emitMessage("Saved \"$cleanDesc\" to Price List")
            }
        }
    }

    fun quickAddPriceItem(item: PriceListItemEntity, qty: Double = 1.0) {
        _editorState.update { state ->
            val existingIdx = state.items.indexOfFirst {
                it.description.equals(item.name, ignoreCase = true) &&
                    it.unit == item.unit &&
                    it.unitPrice == item.defaultPrice
            }
            val updatedList = state.items.toMutableList()
            if (existingIdx >= 0) {
                val existing = updatedList[existingIdx]
                updatedList[existingIdx] = existing.copy(quantity = existing.quantity + qty)
            } else {
                updatedList.add(
                    QuotationItemEntity(
                        description = item.name,
                        category = item.category,
                        quantity = qty,
                        unit = item.unit,
                        unitPrice = item.defaultPrice,
                        sortOrder = updatedList.size
                    )
                )
            }
            state.copy(items = updatedList)
        }
        emitMessage("Added ${item.name}")
    }

    fun removeEditorItem(index: Int) {
        _editorState.update { state ->
            if (index !in state.items.indices) return@update state
            val list = state.items.toMutableList().apply { removeAt(index) }
            state.copy(items = list)
        }
    }

    fun adjustEditorItemQty(index: Int, delta: Double) {
        _editorState.update { state ->
            if (index !in state.items.indices) return@update state
            val list = state.items.toMutableList()
            val current = list[index]
            val nextQty = (current.quantity + delta).coerceAtLeast(0.5)
            list[index] = current.copy(quantity = nextQty)
            state.copy(items = list)
        }
    }

    fun saveCurrentQuotation(openPreviewAfter: Boolean = false) {
        val state = _editorState.value
        if (state.customerName.trim().isEmpty()) {
            _editorState.update { it.copy(customerNameError = "Enter customer name") }
            emitMessage("Please enter a customer name")
            return
        }
        viewModelScope.launch {
            val entity = QuotationEntity(
                id = state.quotationId,
                quoteNumber = state.quoteNumber,
                issueDateMillis = state.issueDateMillis,
                validUntilMillis = state.validUntilMillis,
                customerName = state.customerName.trim(),
                customerPhone = state.customerPhone.trim(),
                customerAddress = state.customerAddress.trim(),
                status = state.status.name,
                discountAmount = state.discountValue,
                transportCost = state.transportValue,
                notesAndTerms = state.notesAndTerms.trim()
            )
            val savedId = repository.saveQuotation(entity, state.items)
            _editorState.update { it.copy(quotationId = savedId) }
            emitMessage("Saved ${state.quoteNumber}")
            if (openPreviewAfter) {
                _backStack.value = listOf(AppScreen.Tabs, AppScreen.Preview(savedId))
            } else {
                _backStack.value = listOf(AppScreen.Tabs)
            }
        }
    }

    // Price List CRUD
    fun savePriceListItem(item: PriceListItemEntity) {
        viewModelScope.launch {
            repository.savePriceItem(item)
            emitMessage(if (item.id == 0L) "Added ${item.name}" else "Updated ${item.name}")
        }
    }

    fun deletePriceListItem(item: PriceListItemEntity) {
        viewModelScope.launch {
            repository.deletePriceItem(item)
            emitMessage("Removed ${item.name}")
        }
    }

    fun startQuoteWithPriceItem(item: PriceListItemEntity) {
        viewModelScope.launch {
            val s = repository.getSettingsOnce()
            val now = System.currentTimeMillis()
            val validUntil = now + s.defaultValidityDays.coerceAtLeast(1) * 86_400_000L
            val nextNumber = repository.generateNextQuoteNumber()
            _editorState.value = EditorUiState(
                isLoaded = true,
                quotationId = 0L,
                quoteNumber = nextNumber,
                issueDateMillis = now,
                validUntilMillis = validUntil,
                customerName = "",
                customerPhone = "",
                customerAddress = "",
                status = QuotationStatus.DRAFT,
                items = listOf(
                    QuotationItemEntity(
                        description = item.name,
                        category = item.category,
                        quantity = 1.0,
                        unit = item.unit,
                        unitPrice = item.defaultPrice,
                        sortOrder = 0
                    )
                ),
                notesAndTerms = s.defaultTerms
            )
            _backStack.update { it + AppScreen.Editor(null) }
        }
    }

    // Settings
    fun saveBusinessSettings(
        businessName: String,
        phone: String,
        address: String,
        defaultValidityDays: Int,
        defaultTerms: String
    ) {
        viewModelScope.launch {
            val current = repository.getSettingsOnce()
            repository.saveSettings(
                current.copy(
                    businessName = businessName.trim().ifBlank { "Woodpaker BuildQuote" },
                    phone = phone.trim(),
                    address = address.trim(),
                    defaultValidityDays = defaultValidityDays.coerceIn(1, 365),
                    defaultTerms = defaultTerms.trim().ifBlank { QuotationConstants.DEFAULT_TERMS }
                )
            )
            emitMessage("Business settings saved")
        }
    }

    fun updateBusinessLogo(uri: Uri) {
        viewModelScope.launch {
            val savedPath = repository.persistLogoFromUri(uri)
            if (savedPath != null) {
                val current = repository.getSettingsOnce()
                repository.saveSettings(current.copy(logoPath = savedPath))
                emitMessage("Business logo updated")
            } else {
                emitMessage("Could not load selected image")
            }
        }
    }

    fun removeBusinessLogo() {
        viewModelScope.launch {
            val current = repository.getSettingsOnce()
            repository.removeLogoFile(current.logoPath)
            repository.saveSettings(current.copy(logoPath = null))
            emitMessage("Logo reset to default emblem")
        }
    }

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    private fun sanitizeDecimalInput(raw: String): String {
        val filtered = raw.filter { it.isDigit() || it == '.' }
        val dotIndex = filtered.indexOf('.')
        return if (dotIndex >= 0) {
            filtered.substring(0, dotIndex + 1) +
                filtered.substring(dotIndex + 1).replace(".", "").take(2)
        } else {
            filtered
        }
    }

    private fun formatEditableNumber(value: Double): String {
        return if (value % 1.0 == 0.0) value.toLong().toString()
        else String.format(java.util.Locale.US, "%.2f", value)
    }

    class Factory(private val repository: QuotationRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository) as T
        }
    }
}
