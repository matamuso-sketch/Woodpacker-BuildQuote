package com.example.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Returns true while the software keyboard (IME) is visible on screen.
 * Used to compact logos and header padding on small phones so form fields
 * and primary save buttons remain comfortable to reach.
 */
@Composable
fun rememberIsImeVisible(): Boolean {
    val density = LocalDensity.current
    return WindowInsets.ime.getBottom(density) > 0
}

/**
 * Adaptive outer horizontal padding based on available container width.
 */
fun adaptiveHorizontalPadding(maxWidth: Dp): Dp {
    return when {
        maxWidth >= 840.dp -> 28.dp
        maxWidth >= 600.dp -> 24.dp
        else -> 16.dp
    }
}

/**
 * Clear external label placed above input fields so labels never clip or
 * crowd outlined borders on small screens or enlarged system fonts.
 */
@Composable
fun FormFieldLabel(
    text: String,
    modifier: Modifier = Modifier,
    required: Boolean = false
) {
    Text(
        text = if (required) "$text *" else text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 2.dp, bottom = 6.dp)
    )
}

/**
 * Convenience wrapper combining an external label above any input field control.
 */
@Composable
fun LabeledFormSection(
    label: String,
    modifier: Modifier = Modifier,
    required: Boolean = false,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        FormFieldLabel(text = label, required = required)
        content()
        Spacer(modifier = Modifier.height(0.dp))
    }
}
