package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BusinessSettingsEntity
import com.example.data.QuotationStatus
import com.example.data.QuotationWithItems
import com.example.ui.components.BusinessLogoThumbnail
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.FloorPlanPhotoCard
import com.example.ui.components.MadeWithWoodPackerFooter
import com.example.ui.components.StatusBadge
import com.example.ui.components.StatusPickerPill
import com.example.ui.components.adaptiveHorizontalPadding
import com.example.ui.theme.BrickRed
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MonoQuoteNumber
import com.example.ui.theme.PaperWhite
import com.example.ui.theme.Sandline
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTimber
import com.example.ui.theme.SlateTimberDeep
import com.example.ui.theme.Terracotta
import com.example.ui.theme.WarmStoneSubtle
import com.example.ui.theme.WhatsAppGreen
import com.example.util.Formatters
import com.example.util.QuotationDocumentGenerator
import com.example.util.QuotationExportHelper
import com.example.util.ShareHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuotationPreviewScreen(
    quotation: QuotationWithItems?,
    settings: BusinessSettingsEntity,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onDuplicate: (QuotationWithItems) -> Unit,
    onDelete: (QuotationWithItems) -> Unit,
    onUpdateStatus: (Long, QuotationStatus) -> Unit,
    onAfterShareOrDownload: () -> Unit,
    onMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isBusy by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showShareMenu by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val qwi = quotation ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                isBusy = true
                val ok = QuotationDocumentGenerator.generatePdfToUri(context, uri, qwi, settings)
                isBusy = false
                onMessage(if (ok) "PDF saved successfully" else "Could not save PDF")
                if (ok) onAfterShareOrDownload()
            }
        }
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val qwi = quotation ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                isBusy = true
                val ok = QuotationExportHelper.writeCsvToUri(context, uri, qwi, settings)
                isBusy = false
                onMessage(if (ok) "CSV saved successfully" else "Could not save CSV")
                if (ok) onAfterShareOrDownload()
            }
        }
    }

    val saveXlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        val qwi = quotation ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                isBusy = true
                val ok = QuotationExportHelper.writeXlsxToUri(context, uri, qwi, settings)
                isBusy = false
                onMessage(if (ok) "Excel (.xlsx) saved successfully" else "Could not save Excel file")
                if (ok) onAfterShareOrDownload()
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = quotation?.quotation?.quoteNumber ?: "Preview",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("preview_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (quotation != null) {
                        IconButton(
                            onClick = {
                                QuotationExportHelper.printQuotation(
                                    context = context,
                                    quotation = quotation,
                                    settings = settings,
                                    onError = onMessage
                                )
                            },
                            modifier = Modifier.testTag("preview_print_button")
                        ) {
                            Icon(Icons.Outlined.Print, contentDescription = "Print quotation")
                        }
                        IconButton(
                            onClick = { onEdit(quotation.quotation.id) },
                            modifier = Modifier.testTag("preview_edit_button")
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit quotation")
                        }
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.testTag("preview_more_menu")
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "More actions")
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Duplicate") },
                                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                                    onClick = { menuExpanded = false; onDuplicate(quotation) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = { menuExpanded = false; showDeleteConfirm = true }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            if (quotation != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 8.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    enabled = !isBusy,
                                    onClick = { showExportMenu = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("preview_download_pdf_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save / Print", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                DropdownMenu(
                                    expanded = showExportMenu,
                                    onDismissRequest = { showExportMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Print (Any / Bluetooth)") },
                                        leadingIcon = { Icon(Icons.Outlined.Print, contentDescription = null) },
                                        onClick = {
                                            showExportMenu = false
                                            QuotationExportHelper.printQuotation(
                                                context = context,
                                                quotation = quotation,
                                                settings = settings,
                                                onError = onMessage
                                            )
                                        }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Save as PDF (.pdf)") },
                                        leadingIcon = { Icon(Icons.Outlined.PictureAsPdf, contentDescription = null) },
                                        onClick = {
                                            showExportMenu = false
                                            val suggested = "${Formatters.safeFileName(quotation.quotation.quoteNumber)}_${Formatters.safeFileName(quotation.quotation.customerName)}.pdf"
                                            savePdfLauncher.launch(suggested)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Save as Excel (.xlsx)") },
                                        leadingIcon = { Icon(Icons.Outlined.TableChart, contentDescription = null) },
                                        onClick = {
                                            showExportMenu = false
                                            val suggested = "${Formatters.safeFileName(quotation.quotation.quoteNumber)}_${Formatters.safeFileName(quotation.quotation.customerName)}.xlsx"
                                            saveXlsxLauncher.launch(suggested)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Save as CSV (.csv)") },
                                        leadingIcon = { Icon(Icons.Outlined.TableChart, contentDescription = null) },
                                        onClick = {
                                            showExportMenu = false
                                            val suggested = "${Formatters.safeFileName(quotation.quotation.quoteNumber)}_${Formatters.safeFileName(quotation.quotation.customerName)}.csv"
                                            saveCsvLauncher.launch(suggested)
                                        }
                                    )
                                }
                            }

                            Box(modifier = Modifier.weight(1.45f)) {
                                Button(
                                    enabled = !isBusy,
                                    onClick = { showShareMenu = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("preview_share_whatsapp_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = WhatsAppGreen,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    if (isBusy) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("WhatsApp / Share", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                DropdownMenu(
                                    expanded = showShareMenu,
                                    onDismissRequest = { showShareMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Send Image to WhatsApp") },
                                        leadingIcon = { Icon(Icons.Outlined.Image, contentDescription = null) },
                                        onClick = {
                                            showShareMenu = false
                                            scope.launch {
                                                isBusy = true
                                                try {
                                                    val imgFile = QuotationDocumentGenerator.generateImageToCache(context, quotation, settings)
                                                    val statusMsg = ShareHelper.shareFile(
                                                        context = context,
                                                        file = imgFile,
                                                        mimeType = "image/png",
                                                        quotation = quotation,
                                                        preferWhatsApp = true,
                                                        businessName = settings.businessName
                                                    )
                                                    onMessage(statusMsg)
                                                    onAfterShareOrDownload()
                                                } catch (_: Exception) {
                                                    onMessage("Could not generate image")
                                                } finally {
                                                    isBusy = false
                                                }
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Send PDF to WhatsApp") },
                                        leadingIcon = { Icon(Icons.Outlined.PictureAsPdf, contentDescription = null) },
                                        onClick = {
                                            showShareMenu = false
                                            scope.launch {
                                                isBusy = true
                                                try {
                                                    val pdfFile = QuotationDocumentGenerator.generatePdfToCache(context, quotation, settings)
                                                    val statusMsg = ShareHelper.shareFile(
                                                        context = context,
                                                        file = pdfFile,
                                                        mimeType = "application/pdf",
                                                        quotation = quotation,
                                                        preferWhatsApp = true,
                                                        businessName = settings.businessName
                                                    )
                                                    onMessage(statusMsg)
                                                    onAfterShareOrDownload()
                                                } catch (_: Exception) {
                                                    onMessage("Could not generate PDF")
                                                } finally {
                                                    isBusy = false
                                                }
                                            }
                                        }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Share PDF (Any App)") },
                                        leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                        onClick = {
                                            showShareMenu = false
                                            scope.launch {
                                                isBusy = true
                                                try {
                                                    val pdfFile = QuotationDocumentGenerator.generatePdfToCache(context, quotation, settings)
                                                    ShareHelper.shareFile(
                                                        context = context,
                                                        file = pdfFile,
                                                        mimeType = "application/pdf",
                                                        quotation = quotation,
                                                        preferWhatsApp = false,
                                                        businessName = settings.businessName
                                                    )
                                                    onAfterShareOrDownload()
                                                } catch (_: Exception) {
                                                    onMessage("Could not share PDF")
                                                } finally {
                                                    isBusy = false
                                                }
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share Excel (.xlsx)") },
                                        leadingIcon = { Icon(Icons.Outlined.TableChart, contentDescription = null) },
                                        onClick = {
                                            showShareMenu = false
                                            scope.launch {
                                                isBusy = true
                                                try {
                                                    val xlsxFile = QuotationExportHelper.generateXlsxToCache(context, quotation, settings)
                                                    ShareHelper.shareFile(
                                                        context = context,
                                                        file = xlsxFile,
                                                        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                        quotation = quotation,
                                                        preferWhatsApp = false,
                                                        businessName = settings.businessName
                                                    )
                                                    onAfterShareOrDownload()
                                                } catch (_: Exception) {
                                                    onMessage("Could not share Excel file")
                                                } finally {
                                                    isBusy = false
                                                }
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share CSV (.csv)") },
                                        leadingIcon = { Icon(Icons.Outlined.TableChart, contentDescription = null) },
                                        onClick = {
                                            showShareMenu = false
                                            scope.launch {
                                                isBusy = true
                                                try {
                                                    val csvFile = QuotationExportHelper.generateCsvToCache(context, quotation, settings)
                                                    ShareHelper.shareFile(
                                                        context = context,
                                                        file = csvFile,
                                                        mimeType = "text/csv",
                                                        quotation = quotation,
                                                        preferWhatsApp = false,
                                                        businessName = settings.businessName
                                                    )
                                                    onAfterShareOrDownload()
                                                } catch (_: Exception) {
                                                    onMessage("Could not share CSV file")
                                                } finally {
                                                    isBusy = false
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (quotation == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Quotation not found", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                val horizontalPadding = adaptiveHorizontalPadding(maxWidth)
                val isNarrowPaper = maxWidth < 380.dp

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 780.dp),
                    contentPadding = PaddingValues(
                        start = horizontalPadding,
                        end = horizontalPadding,
                        top = 12.dp,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Document Status",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StatusPickerPill(
                                status = quotation.statusEnum,
                                onStatusSelected = { onUpdateStatus(quotation.quotation.id, it) }
                            )
                        }
                    }
                    item {
                        A4DocumentPaper(
                            quotation = quotation,
                            settings = settings,
                            isNarrow = isNarrowPaper
                        )
                    }
                    if (!quotation.quotation.floorPlanPhotoPath.isNullOrBlank()) {
                        item {
                            FloorPlanPhotoCard(
                                photoPath = quotation.quotation.floorPlanPhotoPath,
                                title = "Attached Floor Plan Photo",
                                subtitle = "Kept with this quotation for reference (not printed on customer PDF)"
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && quotation != null) {
        ConfirmDeleteDialog(
            title = "Delete ${quotation.quotation.quoteNumber}?",
            message = "This will permanently delete this quotation from your device.",
            onConfirm = {
                showDeleteConfirm = false
                onDelete(quotation)
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun A4DocumentPaper(
    quotation: QuotationWithItems,
    settings: BusinessSettingsEntity,
    isNarrow: Boolean
) {
    val q = quotation.quotation
    val items = quotation.sortedItems
    val totalsWidthFraction = if (isNarrow) 0.96f else 0.72f

    // Crisp authentic A4 white paper surface regardless of dark mode
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("a4_preview_document"),
        shape = RoundedCornerShape(6.dp),
        colors = CardDefaults.cardColors(containerColor = PaperWhite),
        border = BorderStroke(1.dp, Sandline),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top accent header bars
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .background(SlateTimber)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.38f)
                    .height(4.dp)
                    .background(Terracotta)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (isNarrow) 14.dp else 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header: Business identity + Quotation heading (wraps cleanly on narrow phones)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.widthIn(max = 360.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        BusinessLogoThumbnail(
                            logoPath = settings.logoPath,
                            businessName = settings.businessName,
                            size = if (isNarrow) 42.dp else 48.dp
                        )
                        Column {
                            Text(
                                text = settings.businessName.ifBlank { "My Business" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SlateTimberDeep
                            )
                            if (settings.ownerName.isNotBlank()) {
                                Text(
                                    text = settings.ownerName,
                                    fontSize = 11.sp,
                                    color = SlateTextMuted
                                )
                            }
                            if (settings.phone.isNotBlank()) {
                                Text(
                                    text = "Tel: ${settings.phone}",
                                    fontSize = 11.sp,
                                    color = SlateTextMuted
                                )
                            }
                            if (settings.email.isNotBlank()) {
                                Text(
                                    text = settings.email,
                                    fontSize = 10.sp,
                                    color = SlateTextMuted
                                )
                            }
                            if (settings.address.isNotBlank()) {
                                Text(
                                    text = settings.address,
                                    fontSize = 11.sp,
                                    color = SlateTextMuted
                                )
                            }
                        }
                    }

                    Column(horizontalAlignment = if (isNarrow) Alignment.Start else Alignment.End) {
                        Text(
                            text = "QUOTATION",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = SlateTimber
                        )
                        Text(
                            text = q.quoteNumber,
                            style = MonoQuoteNumber,
                            fontSize = 13.sp,
                            color = Terracotta
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Date: ${Formatters.date(q.issueDateMillis)}",
                            fontSize = 10.sp,
                            color = SlateTextMuted
                        )
                        Text(
                            text = "Valid: ${Formatters.date(q.validUntilMillis)}",
                            fontSize = 10.sp,
                            color = SlateTextMuted
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        StatusBadge(status = quotation.statusEnum)
                    }
                }

                HorizontalDivider(color = Sandline)

                // Prepared For Customer block
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(6.dp),
                    color = WarmStoneSubtle
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(68.dp)
                                .background(Terracotta)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "PREPARED FOR",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = Terracotta
                                )
                                Text(
                                    text = "USD",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SlateTimber
                                )
                            }
                            Text(
                                text = q.customerName.ifBlank { "Walk-in Customer" },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = SlateTimberDeep
                            )
                            val metaLine = buildList {
                                if (q.customerPhone.isNotBlank()) add(q.customerPhone)
                                if (q.customerAddress.isNotBlank()) add(q.customerAddress)
                            }.joinToString(" • ").ifBlank { "—" }
                            Text(
                                text = metaLine,
                                fontSize = 11.sp,
                                color = SlateTextMuted
                            )
                        }
                    }
                }

                // Items table
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SlateTimber)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isNarrow) {
                            Text(
                                text = "ITEM & DETAILS",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = PaperWhite,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "TOTAL",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = PaperWhite,
                                textAlign = TextAlign.End
                            )
                        } else {
                            Text(
                                text = "ITEM",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = PaperWhite,
                                modifier = Modifier.weight(2.2f)
                            )
                            Text(
                                text = "QTY",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = PaperWhite,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.9f)
                            )
                            Text(
                                text = "PRICE",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = PaperWhite,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1.0f)
                            )
                            Text(
                                text = "TOTAL",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = PaperWhite,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1.1f)
                            )
                        }
                    }

                    if (items.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No line items added yet.",
                                fontSize = 11.sp,
                                color = SlateTextMuted
                            )
                        }
                    } else {
                        items.forEachIndexed { idx, item ->
                            val rowBg = if (idx % 2 == 1) WarmStoneSubtle else PaperWhite
                            if (isNarrow) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(rowBg)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = item.description,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SlateTimberDeep,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )
                                        Text(
                                            text = Formatters.money(item.lineTotal),
                                            fontFamily = JetBrainsMono,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = SlateTimberDeep
                                        )
                                    }
                                    Text(
                                        text = "${item.category} • ${Formatters.quantity(item.quantity)} ${item.unit} × ${Formatters.money(item.unitPrice)}",
                                        fontSize = 9.5.sp,
                                        color = SlateTextMuted
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(rowBg)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(2.2f)) {
                                        Text(
                                            text = item.description,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SlateTimberDeep,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.category,
                                            fontSize = 9.sp,
                                            color = SlateTextMuted
                                        )
                                    }
                                    Text(
                                        text = "${Formatters.quantity(item.quantity)} ${item.unit}",
                                        fontSize = 10.sp,
                                        color = SlateTimberDeep,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    Text(
                                        text = Formatters.money(item.unitPrice),
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.sp,
                                        color = SlateTimberDeep,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(1.0f)
                                    )
                                    Text(
                                        text = Formatters.money(item.lineTotal),
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = SlateTimberDeep,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(1.1f)
                                    )
                                }
                            }
                            HorizontalDivider(color = Sandline, thickness = 0.5.dp)
                        }
                    }
                }

                // Totals Block
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    SummaryRow(label = "Subtotal", amount = Formatters.money(quotation.subtotal), widthFraction = totalsWidthFraction)
                    if (q.discountAmount > 0.0) {
                        SummaryRow(
                            label = "Discount",
                            amount = "-${Formatters.money(q.discountAmount)}",
                            amountColor = BrickRed,
                            widthFraction = totalsWidthFraction
                        )
                    }
                    SummaryRow(
                        label = "Transport / Delivery",
                        amount = Formatters.money(q.transportCost),
                        widthFraction = totalsWidthFraction
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(totalsWidthFraction),
                        shape = RoundedCornerShape(6.dp),
                        color = SlateTimber
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "GRAND TOTAL",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE2E8F0)
                            )
                            Text(
                                text = Formatters.money(quotation.grandTotal),
                                fontFamily = JetBrainsMono,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = PaperWhite
                            )
                        }
                    }
                }

                HorizontalDivider(color = Sandline)

                // Notes & Terms
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "NOTES & TERMS",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = Terracotta
                    )
                    Text(
                        text = q.notesAndTerms.ifBlank { settings.defaultTerms },
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = SlateTextMuted
                    )
                }

                // Footer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Thank you for your business — ${settings.businessName.ifBlank { "My Business" }}",
                        fontSize = 9.sp,
                        color = SlateTextMuted,
                        textAlign = TextAlign.Center
                    )
                    MadeWithWoodPackerFooter()
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(
    label: String,
    amount: String,
    amountColor: Color = SlateTimberDeep,
    widthFraction: Float = 0.72f
) {
    Row(
        modifier = Modifier.fillMaxWidth(widthFraction),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 11.sp, color = SlateTextMuted)
        Text(
            text = amount,
            fontFamily = JetBrainsMono,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = amountColor
        )
    }
}
