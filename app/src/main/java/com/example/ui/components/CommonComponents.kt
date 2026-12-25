package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Carpenter
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Roofing
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.QuotationStatus
import com.example.data.SyncState
import com.example.ui.theme.BrickRed
import com.example.ui.theme.BrickRedBg
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CobaltBlueBg
import com.example.ui.theme.DraftSlateBg
import com.example.ui.theme.DraftSlateText
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.MonoQuoteNumber
import com.example.ui.theme.SavannahGreenBg
import com.example.ui.theme.SavannahGreenText
import com.example.ui.theme.WarmCream
import com.example.ui.theme.WoodBrown
import java.io.File

@Composable
fun statusColors(status: QuotationStatus): Pair<Color, Color> {
    return when (status) {
        QuotationStatus.DRAFT -> DraftSlateBg to DraftSlateText
        QuotationStatus.SENT -> CobaltBlueBg to CobaltBlue
        QuotationStatus.ACCEPTED -> SavannahGreenBg to SavannahGreenText
        QuotationStatus.REJECTED -> BrickRedBg to BrickRed
    }
}

@Composable
fun categoryIcon(category: String): ImageVector {
    return when (category) {
        "Carpentry" -> Icons.Outlined.Carpenter
        "Roofing" -> Icons.Outlined.Roofing
        "Roofing Material" -> Icons.Outlined.HomeWork
        "Ceiling" -> Icons.Outlined.GridView
        "Building" -> Icons.Outlined.Construction
        "Fascia Boards" -> Icons.Outlined.Layers
        "Coffins" -> Icons.Outlined.Inventory2
        else -> Icons.Outlined.Category
    }
}

@Composable
fun QuoteNumberBadge(quoteNumber: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f))
    ) {
        Text(
            text = quoteNumber,
            style = MonoQuoteNumber,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun StatusBadge(
    status: QuotationStatus,
    modifier: Modifier = Modifier,
    showDropdownChevron: Boolean = false
) {
    val (bg, fg) = statusColors(status)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = fg
            )
            if (showDropdownChevron) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Change status",
                    tint = fg,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun StatusPickerPill(
    status: QuotationStatus,
    onStatusSelected: (QuotationStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { expanded = true }
                .padding(horizontal = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            StatusBadge(status = status, showDropdownChevron = true)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            QuotationStatus.entries.forEach { option ->
                val (_, fg) = statusColors(option)
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(fg)
                            )
                            Text(
                                text = option.label,
                                fontWeight = if (option == status) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onStatusSelected(option)
                    }
                )
            }
        }
    }
}

/**
 * Displays strictly the USER'S OWN uploaded business logo or a clean monogram
 * built from their business name initials — NEVER the Wood Packer app logo.
 */
@Composable
fun BusinessLogoThumbnail(
    logoPath: String?,
    businessName: String = "",
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val fileModel = remember(logoPath) {
        if (!logoPath.isNullOrBlank()) File(logoPath).takeIf { it.exists() } else null
    }
    val initials = remember(businessName) {
        businessName.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifBlank { "MB" }
    }

    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(12.dp),
        color = if (fileModel != null) Color.White else WoodBrown,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        if (fileModel != null) {
            AsyncImage(
                model = fileModel,
                contentDescription = "Business logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(WoodBrown),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    color = WarmCream,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.34f).sp
                )
            }
        }
    }
}

@Composable
fun SyncStatusPill(
    isOnline: Boolean,
    isGuestMode: Boolean,
    syncState: SyncState,
    pendingCount: Int,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon, text) = when {
        !isOnline || isGuestMode -> SyncPillStyle(
            bg = Color(0xFF3A2610),
            fg = Color(0xFFFDE68A),
            icon = Icons.Outlined.WifiOff,
            label = if (isGuestMode) "Offline - saved on phone" else "Offline - saved on phone"
        )
        syncState is SyncState.Syncing -> SyncPillStyle(
            bg = Color(0xFF143C29),
            fg = Color(0xFFBBF7D0),
            icon = Icons.Outlined.CloudSync,
            label = "Syncing…"
        )
        pendingCount > 0 -> SyncPillStyle(
            bg = Color(0xFF3A2610),
            fg = Color(0xFFFDE68A),
            icon = Icons.Outlined.CloudSync,
            label = "Pending sync ($pendingCount)"
        )
        else -> SyncPillStyle(
            bg = Color(0xFF143C29),
            fg = Color(0xFF86EFAC),
            icon = Icons.Outlined.CloudDone,
            label = "Online - synced"
        )
    }

    Surface(
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        ),
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class SyncPillStyle(
    val bg: Color,
    val fg: Color,
    val icon: ImageVector,
    val label: String
)

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    confirmLabel: String = "Delete",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(text = message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

