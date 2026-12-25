package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.auth.AccountAuthProvider
import com.example.auth.attemptAutoSignIn
import com.example.auth.configureAppCheck
import com.example.auth.deleteFirebaseUserAndSignOut
import com.example.auth.detectPrimaryAuthProvider
import com.example.auth.findActivity
import com.example.auth.onGoogleSignInClicked
import com.example.auth.performSignOut
import com.example.auth.reauthenticateWithEmailPassword
import com.example.auth.reauthenticateWithGoogle
import com.example.auth.reauthenticateWithPhoneCredential
import com.example.auth.sendPhoneReauthOtp
import com.example.billing.BillingManager
import com.example.data.GUEST_OWNER_UID
import com.example.ui.AppScreen
import com.example.ui.MainTab
import com.example.ui.MainViewModel
import com.example.ui.components.AdBannerSlot
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CreateBusinessScreen
import com.example.ui.screens.FloorPlanScreen
import com.example.ui.screens.PriceListScreen
import com.example.ui.screens.QuotationEditorScreen
import com.example.ui.screens.QuotationPreviewScreen
import com.example.ui.screens.QuotationsListScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.QuotationManagerTheme
import com.example.util.AdManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private const val PREFS_NAME = "wood_packer_prefs"
private const val KEY_GUEST_MODE = "is_guest_mode"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must configure Firebase App Check before setContent, ViewModels, or any Firebase AI call.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        val app = application as QuotationApp
        setContent {
            QuotationManagerTheme {
                WoodPackerRoot(app = app)
            }
        }
    }
}

@Composable
private fun WoodPackerRoot(app: QuotationApp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val prefs = remember(context) { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    val auth = remember { Firebase.auth }
    var firebaseUser by remember { mutableStateOf<FirebaseUser?>(auth.currentUser) }
    var isGuestMode by remember { mutableStateOf(prefs.getBoolean(KEY_GUEST_MODE, false)) }
    var attemptedAutoSignIn by remember { mutableStateOf(false) }

    val isOnline by app.networkMonitor.isOnline.collectAsStateWithLifecycle()

    LaunchedEffect(firebaseUser?.uid) {
        app.billingManager.setCurrentAccount(firebaseUser?.uid)
    }

    LaunchedEffect(isOnline) {
        if (isOnline) {
            app.billingManager.startAndVerify()
        }
    }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { fa ->
            firebaseUser = fa.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    // Attempt silent Google sign-in once when online and neither signed in nor in guest mode
    LaunchedEffect(isOnline) {
        if (!attemptedAutoSignIn && firebaseUser == null && !isGuestMode && isOnline) {
            attemptedAutoSignIn = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = {
                    firebaseUser = auth.currentUser
                    prefs.edit().putBoolean(KEY_GUEST_MODE, false).apply()
                    isGuestMode = false
                },
                onUnauthenticated = { /* Stay on AuthScreen */ }
            )
        }
    }

    fun setGuest(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GUEST_MODE, enabled).apply()
        isGuestMode = enabled
    }

    if (firebaseUser == null && !isGuestMode) {
        AuthScreen(
            isOnline = isOnline,
            onGoogleAuthSuccess = {
                firebaseUser = auth.currentUser
                setGuest(false)
            },
            onContinueAsGuest = {
                setGuest(true)
            }
        )
        return
    }

    val activeUser = firebaseUser
    val ownerUid = activeUser?.uid ?: GUEST_OWNER_UID
    val activeIsGuest = activeUser == null
    val activeEmail = activeUser?.email.orEmpty()

    key(ownerUid) {
        val vm: MainViewModel = viewModel(
            key = ownerUid,
            factory = MainViewModel.Factory(
                repository = app.repository,
                networkMonitor = app.networkMonitor,
                ownerUid = ownerUid,
                isGuestMode = activeIsGuest,
                userEmail = activeEmail
            )
        )
        val authProvider = detectPrimaryAuthProvider(activeUser)
        val activePhone = activeUser?.phoneNumber.orEmpty()

        QuotationManagerApp(
            viewModel = vm,
            adManager = app.adManager,
            billingManager = app.billingManager,
            activeUser = activeUser,
            authProvider = authProvider,
            accountPhone = activePhone,
            credentialManager = credentialManager,
            onUpgradeGuestSignIn = {
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    scope = scope,
                    onAuthSuccess = {
                        firebaseUser = auth.currentUser
                        setGuest(false)
                    },
                    onAuthError = { msg -> vm.emitMessage(msg) },
                    onAuthCancelled = { /* No-op */ }
                )
            },
            onSignOut = {
                if (activeIsGuest) {
                    setGuest(false)
                } else {
                    performSignOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = {
                            setGuest(false)
                            firebaseUser = null
                        }
                    )
                }
            },
            onAccountDeleted = {
                setGuest(false)
                firebaseUser = null
            }
        )
    }
}

@Composable
private fun QuotationManagerApp(
    viewModel: MainViewModel,
    adManager: AdManager,
    billingManager: BillingManager,
    activeUser: FirebaseUser?,
    authProvider: AccountAuthProvider,
    accountPhone: String,
    credentialManager: CredentialManager,
    onUpgradeGuestSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onAccountDeleted: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var isDeletingAccount by remember { mutableStateOf(false) }
    var deleteOtpSent by remember { mutableStateOf(false) }
    var deleteVerificationId by remember { mutableStateOf<String?>(null) }
    var deleteAutoPhoneCred by remember { mutableStateOf<PhoneAuthCredential?>(null) }
    var deleteErrorMessage by remember { mutableStateOf<String?>(null) }

    val isReady by viewModel.isReady.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isPremium by billingManager.isPremium.collectAsStateWithLifecycle()
    val premiumPrice by billingManager.formattedPrice.collectAsStateWithLifecycle()

    var showRemoveAdsPrompt by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(billingManager) {
        billingManager.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (!isReady) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }
        return
    }

    // Create Your Business onboarding gate for both signed-in and guest users
    if (!settings.profileCompleted || settings.businessName.isBlank()) {
        CreateBusinessScreen(
            existingSettings = settings,
            isGuestMode = viewModel.isGuestMode,
            defaultEmail = viewModel.userEmail,
            onPickLogo = viewModel::updateBusinessLogo,
            onCompleteSetup = viewModel::completeBusinessSetup
        )
        return
    }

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
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val floorPlanUiState by viewModel.floorPlanUiState.collectAsStateWithLifecycle()

    val showBannerAd = currentScreen == AppScreen.Tabs &&
        (selectedTab == MainTab.QUOTES || selectedTab == MainTab.PRICE_LIST) &&
        isOnline &&
        !isPremium

    val maybeShowInterstitial: () -> Unit = {
        adManager.maybeShowInterstitial(
            activity = context.findActivity(),
            isOnline = isOnline,
            isPremium = isPremium,
            onDismissed = {
                if (!isPremium) {
                    showRemoveAdsPrompt = true
                }
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (currentScreen == AppScreen.Tabs &&
                    selectedTab == MainTab.QUOTES &&
                    filteredQuotations.isNotEmpty()
                ) {
                    ExtendedFloatingActionButton(
                        onClick = viewModel::openNewQuotation,
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text("New Quote") },
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.testTag("fab_new_quote")
                    )
                }
            },
            bottomBar = {
                if (currentScreen == AppScreen.Tabs && !isExpanded) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (showBannerAd) {
                                AdBannerSlot(isOnline = isOnline)
                            }
                            AppBottomNavBar(
                                selectedTab = selectedTab,
                                onSelectTab = viewModel::selectTab
                            )
                        }
                    }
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

                Column(modifier = Modifier.weight(1f)) {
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
                                        isOnline = isOnline,
                                        isGuestMode = viewModel.isGuestMode,
                                        syncState = syncState,
                                        pendingSyncCount = pendingSyncCount,
                                        onSyncPillClick = {
                                            if (viewModel.isGuestMode) {
                                                onUpgradeGuestSignIn()
                                            } else {
                                                viewModel.syncNow(silent = false)
                                            }
                                        },
                                        searchQuery = quoteSearch,
                                        selectedStatus = statusFilter,
                                        onSearchChange = viewModel::setQuoteSearch,
                                        onStatusFilterChange = viewModel::setStatusFilter,
                                        onNewQuotation = viewModel::openNewQuotation,
                                        onOpenFloorPlan = viewModel::openFloorPlan,
                                        onOpenPreview = viewModel::openPreview,
                                        onEditQuotation = viewModel::openEditQuotation,
                                        onDuplicateQuotation = viewModel::duplicateQuotation,
                                        onDeleteQuotation = { qwi ->
                                            viewModel.deleteQuotation(qwi.quotation.id, qwi.quotation.quoteNumber)
                                        },
                                        onUpdateStatus = viewModel::updateQuotationStatus,
                                        onAfterShare = maybeShowInterstitial,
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
                                        isOnline = isOnline,
                                        isGuestMode = viewModel.isGuestMode,
                                        accountEmail = viewModel.userEmail,
                                        syncState = syncState,
                                        pendingSyncCount = pendingSyncCount,
                                        onSyncNow = { viewModel.syncNow(silent = false) },
                                        onUpgradeGuestSignIn = onUpgradeGuestSignIn,
                                        onSignOut = onSignOut,
                                        onSaveSettings = viewModel::saveBusinessSettings,
                                        onPickLogo = viewModel::updateBusinessLogo,
                                        onRemoveLogo = viewModel::removeBusinessLogo,
                                        isPremium = isPremium,
                                        premiumPrice = premiumPrice,
                                        onBuyRemoveAds = {
                                            billingManager.launchRemoveAdsPurchase(context.findActivity())
                                        },
                                        onRestorePurchases = {
                                            billingManager.restorePurchases()
                                        },
                                        authProvider = authProvider,
                                        accountPhone = accountPhone,
                                        isDeletingAccount = isDeletingAccount,
                                        deleteOtpSent = deleteOtpSent,
                                        deleteErrorMessage = deleteErrorMessage,
                                        onSendDeleteOtp = {
                                            deleteErrorMessage = null
                                            val act = context.findActivity()
                                            if (act == null) {
                                                deleteErrorMessage = "Cannot send OTP right now."
                                            } else if (!isOnline) {
                                                deleteErrorMessage = "Connect to the internet to send OTP."
                                            } else {
                                                sendPhoneReauthOtp(
                                                    activity = act,
                                                    phoneNumber = accountPhone,
                                                    onCodeSent = { vId ->
                                                        deleteVerificationId = vId
                                                        deleteOtpSent = true
                                                    },
                                                    onAutoVerified = { cred ->
                                                        deleteAutoPhoneCred = cred
                                                        deleteOtpSent = true
                                                    },
                                                    onFailed = { msg ->
                                                        deleteErrorMessage = msg
                                                    }
                                                )
                                            }
                                        },
                                        onClearDeleteState = {
                                            deleteErrorMessage = null
                                            deleteOtpSent = false
                                            deleteVerificationId = null
                                            deleteAutoPhoneCred = null
                                        },
                                        onConfirmDeleteAccount = { password, otpCode ->
                                            deleteErrorMessage = null
                                            if (authProvider == AccountAuthProvider.GUEST || activeUser == null) {
                                                scope.launch {
                                                    isDeletingAccount = true
                                                    try {
                                                        viewModel.deleteLocalDataForCurrentUser()
                                                        onAccountDeleted()
                                                    } finally {
                                                        isDeletingAccount = false
                                                    }
                                                }
                                            } else if (!isOnline) {
                                                deleteErrorMessage = "Please connect to the internet to delete your account."
                                            } else {
                                                scope.launch {
                                                    isDeletingAccount = true
                                                    try {
                                                        // Step 1: Re-authenticate FIRST before deleting any data
                                                        val reauthResult = when (authProvider) {
                                                            AccountAuthProvider.EMAIL_PASSWORD ->
                                                                reauthenticateWithEmailPassword(activeUser, password)
                                                            AccountAuthProvider.PHONE -> {
                                                                val cred = deleteAutoPhoneCred ?: deleteVerificationId?.let { vId ->
                                                                    PhoneAuthProvider.getCredential(vId, otpCode)
                                                                }
                                                                if (cred == null) {
                                                                    Result.failure(IllegalStateException("Request and enter the OTP code first."))
                                                                } else {
                                                                    reauthenticateWithPhoneCredential(activeUser, cred)
                                                                }
                                                            }
                                                            AccountAuthProvider.GOOGLE ->
                                                                reauthenticateWithGoogle(context, credentialManager, activeUser)
                                                            else -> Result.success(Unit)
                                                        }
                                                        if (reauthResult.isFailure) {
                                                            deleteErrorMessage = reauthResult.exceptionOrNull()?.message
                                                                ?: "Verification failed. Nothing was deleted."
                                                            return@launch
                                                        }

                                                        // Step 2: Delete all Firestore data (business, quotations, priceList)
                                                        val cloudResult = viewModel.deleteCloudDataForCurrentUser()
                                                        if (cloudResult.isFailure) {
                                                            deleteErrorMessage = cloudResult.exceptionOrNull()?.message
                                                                ?: "Could not delete cloud data. Please try again online."
                                                            return@launch
                                                        }

                                                        // Step 3: Delete Firebase Auth user & sign out
                                                        val authDeleteResult = deleteFirebaseUserAndSignOut(credentialManager, activeUser)
                                                        if (authDeleteResult.isFailure) {
                                                            deleteErrorMessage = authDeleteResult.exceptionOrNull()?.message
                                                                ?: "Cloud data removed, but failed to delete login account. Please sign in and retry."
                                                            return@launch
                                                        }

                                                        // Step 4: Wipe local Room database & saved logo/floor plan images
                                                        viewModel.deleteLocalDataForCurrentUser()
                                                        onAccountDeleted()
                                                    } finally {
                                                        isDeletingAccount = false
                                                    }
                                                }
                                            }
                                        }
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
                                onSaveQuote = { openPreviewAfter ->
                                    viewModel.saveCurrentQuotation(
                                        openPreviewAfter = openPreviewAfter,
                                        onSaved = {
                                            if (!openPreviewAfter) {
                                                maybeShowInterstitial()
                                            }
                                        }
                                    )
                                },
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
                                    onAfterShareOrDownload = maybeShowInterstitial,
                                    onMessage = viewModel::emitMessage
                                )
                            }

                            is AppScreen.FloorPlan -> FloorPlanScreen(
                                priceList = priceList,
                                isOnline = isOnline,
                                analysisState = floorPlanUiState,
                                onBack = viewModel::popBack,
                                onAnalyzePhoto = { uri ->
                                    viewModel.analyzeFloorPlan(context, uri)
                                },
                                onClearAnalysis = viewModel::clearFloorPlanAnalysis,
                                onCreateQuotation = { photoUri, recommendations, summaryNotes ->
                                    viewModel.createQuotationFromFloorPlan(
                                        photoUri = photoUri,
                                        recommendations = recommendations,
                                        summaryNotes = summaryNotes,
                                        onCreated = maybeShowInterstitial
                                    )
                                },
                                onMessage = viewModel::emitMessage
                            )
                        }
                    }

                    // Banner ad for expanded/tablet screens (quotes & price list only)
                    if (isExpanded && showBannerAd) {
                        AdBannerSlot(isOnline = isOnline)
                    }
                }
            }
        }

        // Post-interstitial polite upsell dialog for one-time Google Play removal
        if (showRemoveAdsPrompt && !isPremium) {
            AlertDialog(
                onDismissRequest = { showRemoveAdsPrompt = false },
                title = { Text("Remove Ads - $premiumPrice Lifetime") },
                text = {
                    Text(
                        "Enjoy Wood Packer Build Quote without banner or popup ads. One-time Google Play Store purchase — no subscription, and works offline once verified."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showRemoveAdsPrompt = false
                            billingManager.launchRemoveAdsPurchase(context.findActivity())
                        }
                    ) {
                        Text("Remove Ads - $premiumPrice Lifetime")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRemoveAdsPrompt = false }) {
                        Text("Not now")
                    }
                }
            )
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
                label = { Text(tab.label, maxLines = 1) },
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
        containerColor = MaterialTheme.colorScheme.surface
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
                label = { Text(tab.label, maxLines = 1) },
                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
            )
        }
    }
}
