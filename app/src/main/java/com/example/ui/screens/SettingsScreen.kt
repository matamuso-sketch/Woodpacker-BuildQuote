package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.auth.AccountAuthProvider
import com.example.data.BusinessSettingsEntity
import com.example.data.SyncState
import com.example.ui.components.BusinessLogoThumbnail
import com.example.ui.components.DeleteAccountDialog
import com.example.ui.components.LabeledFormSection
import com.example.ui.components.MadeWithWoodPackerFooter
import com.example.ui.components.SectionHeader
import com.example.ui.components.SyncStatusPill
import com.example.ui.components.adaptiveHorizontalPadding

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: BusinessSettingsEntity,
    isOnline: Boolean,
    isGuestMode: Boolean,
    accountEmail: String,
    syncState: SyncState,
    pendingSyncCount: Int,
    onSyncNow: () -> Unit,
    onUpgradeGuestSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onSaveSettings: (
        businessName: String,
        ownerName: String,
        phone: String,
        email: String,
        address: String,
        defaultValidityDays: Int,
        defaultTerms: String
    ) -> Unit,
    onPickLogo: (Uri) -> Unit,
    onRemoveLogo: () -> Unit,
    isPremium: Boolean = false,
    premiumPrice: String = "$5.00",
    onBuyRemoveAds: () -> Unit = {},
    onRestorePurchases: () -> Unit = {},
    authProvider: AccountAuthProvider = AccountAuthProvider.GUEST,
    accountPhone: String = "",
    isDeletingAccount: Boolean = false,
    deleteOtpSent: Boolean = false,
    deleteErrorMessage: String? = null,
    onSendDeleteOtp: () -> Unit = {},
    onConfirmDeleteAccount: (password: String, otpCode: String) -> Unit = { _, _ -> },
    onClearDeleteState: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var businessName by remember { mutableStateOf(settings.businessName) }
    var ownerName by remember { mutableStateOf(settings.ownerName) }
    var phone by remember { mutableStateOf(settings.phone) }
    var email by remember { mutableStateOf(settings.email) }
    var address by remember { mutableStateOf(settings.address) }
    var validityDaysText by remember { mutableStateOf(settings.defaultValidityDays.toString()) }
    var defaultTerms by remember { mutableStateOf(settings.defaultTerms) }

    LaunchedEffect(
        settings.businessName,
        settings.ownerName,
        settings.phone,
        settings.email,
        settings.address,
        settings.defaultValidityDays,
        settings.defaultTerms
    ) {
        businessName = settings.businessName
        ownerName = settings.ownerName
        phone = settings.phone
        email = settings.email
        address = settings.address
        validityDaysText = settings.defaultValidityDays.toString()
        defaultTerms = settings.defaultTerms
    }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickLogo(uri)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPadding = adaptiveHorizontalPadding(maxWidth)
        val isNarrow = maxWidth < 380.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 16.dp,
                bottom = 112.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SectionHeader(
                    title = "Settings",
                    subtitle = "Business profile, offline cloud sync & preferences"
                )
            }

            // Account & Cloud Sync Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isGuestMode) "Offline Guest Account" else "Cloud Account",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isGuestMode) {
                                        "Saved on this phone only"
                                    } else {
                                        accountEmail.ifBlank { "Google Account" }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        SyncStatusPill(
                            isOnline = isOnline,
                            isGuestMode = isGuestMode,
                            syncState = syncState,
                            pendingCount = pendingSyncCount,
                            modifier = Modifier.testTag("settings_sync_pill")
                        )

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isGuestMode) {
                                Button(
                                    onClick = onUpgradeGuestSignIn,
                                    modifier = Modifier
                                        .then(if (isNarrow) Modifier.fillMaxWidth() else Modifier.weight(1f))
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_guest_sign_in_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudSync,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Sign in & Sync", maxLines = 1)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onSyncNow,
                                    enabled = isOnline && syncState !is SyncState.Syncing,
                                    modifier = Modifier
                                        .then(if (isNarrow) Modifier.fillMaxWidth() else Modifier.weight(1f))
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_sync_now_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudSync,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Sync Now", maxLines = 1)
                                }
                            }

                            OutlinedButton(
                                onClick = onSignOut,
                                modifier = Modifier
                                    .then(if (isNarrow) Modifier.fillMaxWidth() else Modifier)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_sign_out_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f))
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isGuestMode) "Exit Guest" else "Sign Out",
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        TextButton(
                            onClick = {
                                onClearDeleteState()
                                showDeleteAccountDialog = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_delete_account_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteForever,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Delete Account",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Business Logo Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        BusinessLogoThumbnail(
                            logoPath = settings.logoPath,
                            businessName = businessName,
                            size = if (isNarrow) 56.dp else 72.dp
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Your Business Logo",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Shown on your quote header, PDF, and WhatsApp image",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_upload_logo_button"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.UploadFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Upload Logo", maxLines = 1)
                                }
                                if (!settings.logoPath.isNullOrBlank()) {
                                    TextButton(
                                        onClick = onRemoveLogo,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Remove logo",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Business Profile Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SectionHeader(
                            title = "Business Profile",
                            subtitle = "Always printed on your quotations instead of Wood Packer"
                        )
                        LabeledFormSection(label = "Business name", required = true) {
                            OutlinedTextField(
                                value = businessName,
                                onValueChange = { businessName = it },
                                leadingIcon = { Icon(Icons.Outlined.Business, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("settings_business_name_input")
                            )
                        }
                        LabeledFormSection(label = "Owner name") {
                            OutlinedTextField(
                                value = ownerName,
                                onValueChange = { ownerName = it },
                                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("settings_owner_name_input")
                            )
                        }
                        LabeledFormSection(label = "Phone / WhatsApp number") {
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                placeholder = { Text("e.g. +263 77 123 4567") },
                                leadingIcon = { Icon(Icons.Outlined.Phone, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("settings_phone_input")
                            )
                        }
                        LabeledFormSection(label = "Business email") {
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                placeholder = { Text("e.g. sales@yourbusiness.co.zw") },
                                leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("settings_email_input")
                            )
                        }
                        LabeledFormSection(label = "Address / town") {
                            OutlinedTextField(
                                value = address,
                                onValueChange = { address = it },
                                placeholder = { Text("e.g. Harare, Zimbabwe") },
                                leadingIcon = { Icon(Icons.Outlined.LocationOn, contentDescription = null) },
                                singleLine = false,
                                maxLines = 3,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("settings_address_input")
                            )
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Currency",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = settings.currency.ifBlank { "USD" },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Quotation Defaults Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SectionHeader(title = "Quotation Defaults")
                        LabeledFormSection(label = "Default validity (days)") {
                            OutlinedTextField(
                                value = validityDaysText,
                                onValueChange = { raw -> validityDaysText = raw.filter { it.isDigit() }.take(3) },
                                leadingIcon = { Icon(Icons.Outlined.CalendarToday, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("settings_validity_input")
                            )
                        }
                        LabeledFormSection(label = "Default terms & conditions") {
                            OutlinedTextField(
                                value = defaultTerms,
                                onValueChange = { defaultTerms = it },
                                minLines = 4,
                                maxLines = 8,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_terms_input")
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Button(
                            onClick = {
                                val days = validityDaysText.toIntOrNull()?.coerceIn(1, 365) ?: 14
                                onSaveSettings(
                                    businessName,
                                    ownerName,
                                    phone,
                                    email,
                                    address,
                                    days,
                                    defaultTerms
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .testTag("settings_save_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save Business Profile", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Remove Ads - $5 Lifetime (Google Play Store ONLY, one-time INAPP)
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isPremium) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        }
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isPremium) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier.testTag("settings_premium_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (isPremium) Icons.Outlined.CheckCircle else Icons.Outlined.WorkspacePremium,
                                contentDescription = null,
                                tint = if (isPremium) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(30.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (isPremium) {
                                        "Premium - Ads Removed (Lifetime)"
                                    } else {
                                        "Remove Ads - $premiumPrice Lifetime"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isPremium) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                                Text(
                                    text = if (isPremium) {
                                        "Thank you for supporting Wood Packer Build Quote! All banner and popup ads are permanently removed, even offline."
                                    } else {
                                        "One-time Google Play Store purchase (no subscription). All quotation features stay free for everyone."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isPremium) {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                    }
                                )
                            }
                        }

                        if (!isPremium) {
                            Button(
                                onClick = onBuyRemoveAds,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("settings_remove_ads_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Block,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Remove Ads - $premiumPrice Lifetime")
                            }
                        }

                        OutlinedButton(
                            onClick = onRestorePurchases,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_restore_purchase_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Restore Purchase")
                        }
                    }
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    MadeWithWoodPackerFooter()
                }
            }
        }
    }

    if (showDeleteAccountDialog) {
        DeleteAccountDialog(
            authProvider = authProvider,
            isOnline = isOnline,
            accountEmail = accountEmail,
            accountPhone = accountPhone,
            isBusy = isDeletingAccount,
            otpSent = deleteOtpSent,
            errorMessage = deleteErrorMessage,
            onSendPhoneOtp = onSendDeleteOtp,
            onConfirmDelete = onConfirmDeleteAccount,
            onDismiss = {
                showDeleteAccountDialog = false
                onClearDeleteState()
            }
        )
    }
}
