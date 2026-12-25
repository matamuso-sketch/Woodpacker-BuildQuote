package com.example.ui

import android.content.Context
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
import com.example.data.SyncState
import com.example.floorplan.FloorPlanAiAnalyzer
import com.example.floorplan.FloorPlanAnalysisResult
import com.example.floorplan.RecommendedMaterial
import com.example.util.NetworkMonitor
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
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
    data object FloorPlan : AppScreen
}

sealed interface FloorPlanUiState {
    data object Idle : FloorPlanUiState
    data object Analyzing : FloorPlanUiState
    data class Success(val result: FloorPlanAnalysisResult) : FloorPlanUiState
    data class Error(val message: String) : FloorPlanUiState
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
    val remoteId: String = "",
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
    val floorPlanPhotoPath: String? = null,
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

class MainViewModel(
    private val repository: QuotationRepository,
    private val networkMonitor: NetworkMonitor,
    val ownerUid: String,
    val isGuestMode: Boolean,
    val userEmail: String
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(MainTab.QUOTES)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _backStack = MutableStateFlow<List<AppScreen>>(listOf(AppScreen.Tabs))
    val currentScreen: StateFlow<AppScreen> = _backStack
        .combine(_selectedTab) { stack, _ -> stack.lastOrNull() ?: AppScreen.Tabs }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppScreen.Tabs)

    val canNavigateBack: StateFlow<Boolean> = _backStack
        .combine(_selectedTab) { stack, _ -> stack.size > 1 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    // Network & Sync state
    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    val pendingSyncCount: StateFlow<Int> = repository.observePendingSyncCount(ownerUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // Flag to avoid flashing CreateBusinessScreen before initial Room seeding completes
    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    // Search & Filters
    private val _quoteSearchQuery = MutableStateFlow("")
    val quoteSearchQuery: StateFlow<String> = _quoteSearchQuery.asStateFlow()

    private val _selectedStatusFilter = MutableStateFlow<QuotationStatus?>(null)
    val selectedStatusFilter: StateFlow<QuotationStatus?> = _selectedStatusFilter.asStateFlow()

    private val _priceSearchQuery = MutableStateFlow("")
    val priceSearchQuery: StateFlow<String> = _priceSearchQuery.asStateFlow()

    private val _selectedPriceCategory = MutableStateFlow<String?>(null)
    val selectedPriceCategory: StateFlow<String?> = _selectedPriceCategory.asStateFlow()

    // Reactive owner-scoped DB streams
    private val ownerQuotationsFlow = repository.observeQuotations(ownerUid)
    private val ownerPriceListFlow = repository.observePriceList(ownerUid)

    val allQuotations: StateFlow<List<QuotationWithItems>> = ownerQuotationsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredQuotations: StateFlow<List<QuotationWithItems>> = combine(
        ownerQuotationsFlow,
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

    val summary: StateFlow<QuoteListSummary> = ownerQuotationsFlow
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

    val priceList: StateFlow<List<PriceListItemEntity>> = ownerPriceListFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredPriceList: StateFlow<List<PriceListItemEntity>> = combine(
        ownerPriceListFlow,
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

    private val _hasSettingsEmission = MutableStateFlow(false)
    val settings: StateFlow<BusinessSettingsEntity> = repository.observeSettings(ownerUid)
        .onEach { _hasSettingsEmission.value = true }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            BusinessSettingsEntity(ownerUid = ownerUid, email = userEmail)
        )

    val isReady: StateFlow<Boolean> = combine(_isInitialized, _hasSettingsEmission) { init, loaded ->
        init && loaded
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _editorState = MutableStateFlow(EditorUiState())
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    private val floorPlanAnalyzer = FloorPlanAiAnalyzer()
    private val _floorPlanUiState = MutableStateFlow<FloorPlanUiState>(FloorPlanUiState.Idle)
    val floorPlanUiState: StateFlow<FloorPlanUiState> = _floorPlanUiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.ensureSeededForOwner(ownerUid)
            if (!isGuestMode) {
                val imported = repository.importGuestDataIntoAccount(ownerUid)
                if (imported > 0) {
                    emitMessage("Imported $imported offline guest record${if (imported == 1) "" else "s"} to your account")
                }
            }
            _isInitialized.value = true
            if (!isGuestMode && networkMonitor.isOnline.value) {
                syncNow(silent = true)
            }
        }

        // Automatically sync in background whenever connectivity returns
        if (!isGuestMode) {
            viewModelScope.launch {
                networkMonitor.isOnline
                    .collect { online ->
                        if (online && _isInitialized.value) {
                            syncNow(silent = true)
                        }
                    }
            }
        }
    }

    fun syncNow(silent: Boolean = false) {
        if (isGuestMode) {
            if (!silent) emitMessage("Sign in with Google to sync to the cloud")
            return
        }
        if (!networkMonitor.isOnline.value) {
            if (!silent) emitMessage("Offline — saved safely on phone")
            return
        }
        viewModelScope.launch {
            _syncState.value = SyncState.Syncing
            val result = repository.syncManager.syncUserData(ownerUid)
            result.fold(
                onSuccess = {
                    _syncState.value = SyncState.Synced(System.currentTimeMillis())
                    if (!silent) emitMessage("Online - synced")
                },
                onFailure = { e ->
                    _syncState.value = SyncState.Error(e.localizedMessage ?: "Sync failed")
                    if (!silent) emitMessage("Saved on phone — sync will retry when online")
                }
            )
        }
    }

    private fun triggerBackgroundSync() {
        if (!isGuestMode && networkMonitor.isOnline.value) {
            syncNow(silent = true)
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
            val s = repository.getSettingsOnce(ownerUid)
            val now = System.currentTimeMillis()
            val validUntil = now + s.defaultValidityDays.coerceAtLeast(1) * 86_400_000L
            val nextNumber = repository.generateNextQuoteNumber(ownerUid)
            _editorState.value = EditorUiState(
                isLoaded = true,
                quotationId = 0L,
                remoteId = "",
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
                notesAndTerms = s.defaultTerms,
                floorPlanPhotoPath = null
            )
            _backStack.update { it + AppScreen.Editor(null) }
        }
    }

    fun openEditQuotation(quotationId: Long) {
        viewModelScope.launch {
            val qwi = repository.getQuotationById(ownerUid, quotationId)
            if (qwi == null) {
                emitMessage("Quotation not found")
                return@launch
            }
            val q = qwi.quotation
            _editorState.value = EditorUiState(
                isLoaded = true,
                quotationId = q.id,
                remoteId = q.remoteId,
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
                notesAndTerms = q.notesAndTerms,
                floorPlanPhotoPath = q.floorPlanPhotoPath
            )
            _backStack.update { it + AppScreen.Editor(quotationId) }
        }
    }

    fun openPreview(quotationId: Long) {
        _backStack.update { stack ->
            if (stack.lastOrNull() == AppScreen.Preview(quotationId)) stack
            else stack + AppScreen.Preview(quotationId)
        }
    }

    fun openFloorPlan() {
        _floorPlanUiState.value = FloorPlanUiState.Idle
        _backStack.update { stack ->
            if (stack.lastOrNull() == AppScreen.FloorPlan) stack
            else stack + AppScreen.FloorPlan
        }
    }

    fun clearFloorPlanAnalysis() {
        _floorPlanUiState.value = FloorPlanUiState.Idle
    }

    fun analyzeFloorPlan(context: Context, imageUri: Uri) {
        if (!networkMonitor.isOnline.value) {
            _floorPlanUiState.value = FloorPlanUiState.Error("Offline — AI photo reading needs internet.")
            return
        }
        viewModelScope.launch {
            _floorPlanUiState.value = FloorPlanUiState.Analyzing
            val result = floorPlanAnalyzer.analyzeImage(context, imageUri)
            result.fold(
                onSuccess = { analysis ->
                    _floorPlanUiState.value = FloorPlanUiState.Success(analysis)
                    if (!analysis.dimensionsClear) {
                        emitMessage("Some dimensions were unclear — please confirm longest wall length")
                    } else {
                        emitMessage("Detected ${analysis.rooms.size} room${if (analysis.rooms.size == 1) "" else "s"}")
                    }
                },
                onFailure = { error ->
                    _floorPlanUiState.value = FloorPlanUiState.Error(
                        error.localizedMessage ?: "Could not read floor plan photo."
                    )
                }
            )
        }
    }

    fun createQuotationFromFloorPlan(
        photoUri: Uri?,
        recommendations: List<RecommendedMaterial>,
        summaryNotes: String,
        onCreated: () -> Unit
    ) {
        viewModelScope.launch {
            val savedPhotoPath = if (photoUri != null) {
                repository.persistFloorPlanPhoto(ownerUid, photoUri)
            } else {
                null
            }
            val s = repository.getSettingsOnce(ownerUid)
            val now = System.currentTimeMillis()
            val validUntil = now + s.defaultValidityDays.coerceAtLeast(1) * 86_400_000L
            val nextNumber = repository.generateNextQuoteNumber(ownerUid)
            val lineItems = recommendations.mapIndexed { index, mat ->
                QuotationItemEntity(
                    description = mat.description,
                    category = mat.category,
                    quantity = mat.quantity,
                    unit = mat.unit,
                    unitPrice = mat.unitPrice,
                    sortOrder = index
                )
            }
            val combinedNotes = listOf(summaryNotes.trim(), s.defaultTerms.trim())
                .filter { it.isNotBlank() }
                .joinToString("\n\n")

            _editorState.value = EditorUiState(
                isLoaded = true,
                quotationId = 0L,
                remoteId = "",
                quoteNumber = nextNumber,
                issueDateMillis = now,
                validUntilMillis = validUntil,
                customerName = "",
                customerPhone = "",
                customerAddress = "",
                status = QuotationStatus.DRAFT,
                items = lineItems,
                discountText = "",
                transportText = "",
                notesAndTerms = combinedNotes,
                floorPlanPhotoPath = savedPhotoPath
            )
            _backStack.value = listOf(AppScreen.Tabs, AppScreen.Editor(null))
            emitMessage("Loaded ${lineItems.size} recommended items into quotation")
            onCreated()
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
            repository.updateStatus(ownerUid, id, status)
            emitMessage("Marked as ${status.label}")
            triggerBackgroundSync()
        }
    }

    fun duplicateQuotation(quotation: QuotationWithItems) {
        viewModelScope.launch {
            val newId = repository.duplicateQuotation(ownerUid, quotation)
            emitMessage("Duplicated ${quotation.quotation.quoteNumber}")
            triggerBackgroundSync()
            openEditQuotation(newId)
        }
    }

    fun deleteQuotation(id: Long, quoteNumber: String, returnToTabs: Boolean = false) {
        viewModelScope.launch {
            repository.deleteQuotation(ownerUid, id)
            emitMessage("Deleted $quoteNumber")
            if (returnToTabs) {
                _backStack.value = listOf(AppScreen.Tabs)
            }
            triggerBackgroundSync()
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
                    ownerUid,
                    PriceListItemEntity(
                        ownerUid = ownerUid,
                        name = cleanDesc,
                        category = category,
                        unit = unit,
                        defaultPrice = unitPrice.coerceAtLeast(0.0),
                        isPreloaded = false
                    )
                )
                emitMessage("Saved \"$cleanDesc\" to Price List")
                triggerBackgroundSync()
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

    fun saveCurrentQuotation(
        openPreviewAfter: Boolean = false,
        onSaved: (() -> Unit)? = null
    ) {
        val state = _editorState.value
        if (state.customerName.trim().isEmpty()) {
            _editorState.update { it.copy(customerNameError = "Enter customer name") }
            emitMessage("Please enter a customer name")
            return
        }
        viewModelScope.launch {
            val entity = QuotationEntity(
                id = state.quotationId,
                ownerUid = ownerUid,
                remoteId = state.remoteId,
                quoteNumber = state.quoteNumber,
                issueDateMillis = state.issueDateMillis,
                validUntilMillis = state.validUntilMillis,
                customerName = state.customerName.trim(),
                customerPhone = state.customerPhone.trim(),
                customerAddress = state.customerAddress.trim(),
                status = state.status.name,
                discountAmount = state.discountValue,
                transportCost = state.transportValue,
                notesAndTerms = state.notesAndTerms.trim(),
                floorPlanPhotoPath = state.floorPlanPhotoPath
            )
            val savedId = repository.saveQuotation(ownerUid, entity, state.items)
            _editorState.update { it.copy(quotationId = savedId) }
            emitMessage(
                if (!isGuestMode && networkMonitor.isOnline.value) {
                    "Saved ${state.quoteNumber}"
                } else {
                    "Saved ${state.quoteNumber} on phone"
                }
            )
            if (openPreviewAfter) {
                _backStack.value = listOf(AppScreen.Tabs, AppScreen.Preview(savedId))
            } else {
                _backStack.value = listOf(AppScreen.Tabs)
            }
            triggerBackgroundSync()
            onSaved?.invoke()
        }
    }

    // Price List CRUD
    fun savePriceListItem(item: PriceListItemEntity) {
        viewModelScope.launch {
            repository.savePriceItem(ownerUid, item)
            emitMessage(if (item.id == 0L) "Added ${item.name}" else "Updated ${item.name}")
            triggerBackgroundSync()
        }
    }

    fun deletePriceListItem(item: PriceListItemEntity) {
        viewModelScope.launch {
            repository.deletePriceItem(ownerUid, item)
            emitMessage("Removed ${item.name}")
            triggerBackgroundSync()
        }
    }

    fun startQuoteWithPriceItem(item: PriceListItemEntity) {
        viewModelScope.launch {
            val s = repository.getSettingsOnce(ownerUid)
            val now = System.currentTimeMillis()
            val validUntil = now + s.defaultValidityDays.coerceAtLeast(1) * 86_400_000L
            val nextNumber = repository.generateNextQuoteNumber(ownerUid)
            _editorState.value = EditorUiState(
                isLoaded = true,
                quotationId = 0L,
                remoteId = "",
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

    // Business profile onboarding & Settings
    fun completeBusinessSetup(
        businessName: String,
        ownerName: String,
        phone: String,
        email: String,
        address: String
    ) {
        val cleanName = businessName.trim()
        if (cleanName.isEmpty()) return
        viewModelScope.launch {
            val current = repository.getSettingsOnce(ownerUid)
            repository.saveSettings(
                ownerUid,
                current.copy(
                    businessName = cleanName,
                    ownerName = ownerName.trim(),
                    phone = phone.trim(),
                    email = email.trim(),
                    address = address.trim(),
                    currency = "USD",
                    profileCompleted = true
                )
            )
            emitMessage("Business profile created")
            triggerBackgroundSync()
        }
    }

    fun saveBusinessSettings(
        businessName: String,
        ownerName: String,
        phone: String,
        email: String,
        address: String,
        defaultValidityDays: Int,
        defaultTerms: String
    ) {
        val cleanName = businessName.trim()
        if (cleanName.isEmpty()) {
            emitMessage("Business name cannot be empty")
            return
        }
        viewModelScope.launch {
            val current = repository.getSettingsOnce(ownerUid)
            repository.saveSettings(
                ownerUid,
                current.copy(
                    businessName = cleanName,
                    ownerName = ownerName.trim(),
                    phone = phone.trim(),
                    email = email.trim(),
                    address = address.trim(),
                    currency = "USD",
                    defaultValidityDays = defaultValidityDays.coerceIn(1, 365),
                    defaultTerms = defaultTerms.trim().ifBlank { QuotationConstants.DEFAULT_TERMS },
                    profileCompleted = true
                )
            )
            emitMessage("Business profile saved")
            triggerBackgroundSync()
        }
    }

    fun updateBusinessLogo(uri: Uri) {
        viewModelScope.launch {
            val savedPath = repository.persistLogoFromUri(ownerUid, uri)
            if (savedPath != null) {
                val current = repository.getSettingsOnce(ownerUid)
                repository.saveSettings(ownerUid, current.copy(logoPath = savedPath))
                emitMessage("Business logo updated")
                triggerBackgroundSync()
            } else {
                emitMessage("Could not load selected image")
            }
        }
    }

    fun removeBusinessLogo() {
        viewModelScope.launch {
            val current = repository.getSettingsOnce(ownerUid)
            repository.removeLogoFile(current.logoPath)
            repository.saveSettings(ownerUid, current.copy(logoPath = null))
            emitMessage("Logo removed")
            triggerBackgroundSync()
        }
    }

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    suspend fun deleteCloudDataForCurrentUser(): Result<Unit> {
        return repository.syncManager.deleteAllUserData(ownerUid)
    }

    suspend fun deleteLocalDataForCurrentUser() {
        repository.deleteAllLocalDataForOwner(ownerUid)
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

    class Factory(
        private val repository: QuotationRepository,
        private val networkMonitor: NetworkMonitor,
        private val ownerUid: String,
        private val isGuestMode: Boolean,
        private val userEmail: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, networkMonitor, ownerUid, isGuestMode, userEmail) as T
        }
    }
}
