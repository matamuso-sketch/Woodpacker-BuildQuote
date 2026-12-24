package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppScreen
import com.example.ui.MainTab
import com.example.ui.MainViewModel
import com.example.ui.screens.PriceListScreen
import com.example.ui.screens.QuotationEditorScreen
import com.example.ui.screens.QuotationPreviewScreen
import com.example.ui.screens.QuotationsListScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.QuotationManagerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = (application as QuotationApp).repository
        setContent {
            QuotationManagerTheme {
                val vm: MainViewModel = viewModel(factory = MainViewModel.Factory(repository))
                QuotationManagerApp(viewModel = vm)
            }
        }
    }
}

@Composable
private fun QuotationManagerApp(viewModel: MainViewModel) {
    val snackbarHostState = remember { SnackbarHostState() }

    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val allQuotations by viewModel.allQuotations.collectAsStateWithLifecycle()
    val filteredQuotations by viewModel.filteredQuotations.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val quoteSearch by viewModel.quoteSearchQuery.collectAsStateWithLifecycle()
    val statusFilter by viewModel.selectedStatusFilter.collectAsStateWithLifecycle()
    val priceList by viewModel.priceList.collectAsStateWithLifecycle()
    val filteredPrices by viewModel.filteredPriceList.collectAsStateWithLifecycle()
    val priceSearch by viewModel.priceSearchQuery.collectAsStateWithLifecycle()
    val priceCategory by viewModel.selectedPriceCategory.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (currentScreen == AppScreen.Tabs && selectedTab == MainTab.QUOTES) {
                    ExtendedFloatingActionButton(
                        onClick = viewModel::openNewQuotation,
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text("New Quote") },
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier
                            .then(if (!isExpanded) Modifier else Modifier.navigationBarsPadding())
                            .testTag("fab_new_quote")
                    )
                }
            },
            bottomBar = {
                if (currentScreen == AppScreen.Tabs && !isExpanded) {
                    AppBottomNavBar(
                        selectedTab = selectedTab,
                        onSelectTab = viewModel::selectTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (currentScreen == AppScreen.Tabs && isExpanded) {
                    AppNavRail(
                        selectedTab = selectedTab,
                        onSelectTab = viewModel::selectTab
                    )
                }

                Crossfade(
                    targetState = currentScreen,
                    label = "app_screen_crossfade",
                    modifier = Modifier.weight(1f)
                ) { screen ->
                    when (screen) {
                        is AppScreen.Tabs -> {
                            when (selectedTab) {
                                MainTab.QUOTES -> QuotationsListScreen(
                                    quotations = filteredQuotations,
                                    totalCountInDb = allQuotations.size,
                                    summary = summary,
                                    settings = settings,
                                    searchQuery = quoteSearch,
                                    selectedStatus = statusFilter,
                                    onSearchChange = viewModel::setQuoteSearch,
                                    onStatusFilterChange = viewModel::setStatusFilter,
                                    onNewQuotation = viewModel::openNewQuotation,
                                    onOpenPreview = viewModel::openPreview,
                                    onEditQuotation = viewModel::openEditQuotation,
                                    onDuplicateQuotation = viewModel::duplicateQuotation,
                                    onDeleteQuotation = { qwi ->
                                        viewModel.deleteQuotation(qwi.quotation.id, qwi.quotation.quoteNumber)
                                    },
                                    onUpdateStatus = viewModel::updateQuotationStatus,
                                    onMessage = viewModel::emitMessage
                                )

                                MainTab.PRICE_LIST -> PriceListScreen(
                                    items = filteredPrices,
                                    totalCount = priceList.size,
                                    searchQuery = priceSearch,
                                    selectedCategory = priceCategory,
                                    onSearchChange = viewModel::setPriceSearch,
                                    onCategoryChange = viewModel::setPriceCategory,
                                    onSaveItem = viewModel::savePriceListItem,
                                    onDeleteItem = viewModel::deletePriceListItem,
                                    onUseInQuote = viewModel::startQuoteWithPriceItem
                                )

                                MainTab.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    onSaveSettings = viewModel::saveBusinessSettings,
                                    onPickLogo = viewModel::updateBusinessLogo,
                                    onRemoveLogo = viewModel::removeBusinessLogo
                                )
                            }
                        }

                        is AppScreen.Editor -> QuotationEditorScreen(
                            state = editorState,
                            priceList = priceList,
                            onBack = viewModel::popBack,
                            onCustomerNameChange = viewModel::updateEditorCustomerName,
                            onCustomerPhoneChange = viewModel::updateEditorCustomerPhone,
                            onCustomerAddressChange = viewModel::updateEditorCustomerAddress,
                            onIssueDateChange = viewModel::updateEditorIssueDate,
                            onValidUntilChange = viewModel::updateEditorValidUntil,
                            onStatusChange = viewModel::updateEditorStatus,
                            onDiscountChange = viewModel::updateEditorDiscount,
                            onTransportChange = viewModel::updateEditorTransport,
                            onNotesChange = viewModel::updateEditorNotes,
                            onQuickAddItem = { item -> viewModel.quickAddPriceItem(item) },
                            onSaveLineItem = viewModel::addOrUpdateEditorItem,
                            onRemoveItem = viewModel::removeEditorItem,
                            onAdjustQty = viewModel::adjustEditorItemQty,
                            onSaveQuote = viewModel::saveCurrentQuotation,
                            onDeleteQuote = if (editorState.isEditingExisting) {
                                {
                                    viewModel.deleteQuotation(
                                        editorState.quotationId,
                                        editorState.quoteNumber,
                                        returnToTabs = true
                                    )
                                }
                            } else null
                        )

                        is AppScreen.Preview -> {
                            val quote = allQuotations.firstOrNull { it.quotation.id == screen.quotationId }
                            QuotationPreviewScreen(
                                quotation = quote,
                                settings = settings,
                                onBack = viewModel::popBack,
                                onEdit = viewModel::openEditQuotation,
                                onDuplicate = viewModel::duplicateQuotation,
                                onDelete = { qwi ->
                                    viewModel.deleteQuotation(
                                        qwi.quotation.id,
                                        qwi.quotation.quoteNumber,
                                        returnToTabs = true
                                    )
                                },
                                onUpdateStatus = viewModel::updateQuotationStatus,
                                onMessage = viewModel::emitMessage
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppBottomNavBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp
    ) {
        MainTab.entries.forEach { tab ->
            val selected = selectedTab == tab
            val icon = when (tab) {
                MainTab.QUOTES -> if (selected) Icons.Rounded.Description else Icons.Outlined.Description
                MainTab.PRICE_LIST -> if (selected) Icons.Rounded.Inventory2 else Icons.Outlined.Inventory2
                MainTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
            }
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = { Icon(imageVector = icon, contentDescription = tab.label) },
                label = { Text(tab.label) },
                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer
                )
            )
        }
    }
}

@Composable
private fun AppNavRail(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        MainTab.entries.forEach { tab ->
            val selected = selectedTab == tab
            val icon = when (tab) {
                MainTab.QUOTES -> if (selected) Icons.Rounded.Description else Icons.Outlined.Description
                MainTab.PRICE_LIST -> if (selected) Icons.Rounded.Inventory2 else Icons.Outlined.Inventory2
                MainTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
            }
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = { Icon(imageVector = icon, contentDescription = tab.label) },
                label = { Text(tab.label) },
                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
            )
        }
    }
}
