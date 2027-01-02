package com.brow.browser.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.brow.browser.engine.WebPromptRequest
import com.brow.browser.ui.components.BrowAlertDialog
import com.brow.browser.ui.components.BrowBottomSheet
import com.brow.browser.ui.components.BrowDivider
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.BrowSheetHeader
import com.brow.browser.ui.components.BrowTextField
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.BrowRadius
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceHover
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary
import org.mozilla.geckoview.GeckoSession
import java.util.Calendar
import java.util.Locale

private data class FlatChoiceRow(
    val id: String,
    val label: String,
    val isHeader: Boolean = false,
    val isSeparator: Boolean = false,
    val disabled: Boolean = false,
    val selected: Boolean = false,
    val indent: Boolean = false
)

private val PRESET_HEX_COLORS = listOf(
    "#FFFFFF", "#09090B", "#EF4444", "#F97316", "#F59E0B", "#10B981",
    "#22D3EE", "#4F8CFF", "#6366F1", "#A855F7", "#EC4899", "#9CA3AF"
)

@Composable
fun WebPromptHost(request: WebPromptRequest) {
    when (request) {
        is WebPromptRequest.Choice -> ChoicePromptSheet(request)
        is WebPromptRequest.Alert -> WebAlertDialog(request)
        is WebPromptRequest.Confirm -> WebConfirmDialog(request)
        is WebPromptRequest.TextInput -> WebTextInputDialog(request)
        is WebPromptRequest.ColorPicker -> WebColorPickerDialog(request)
        is WebPromptRequest.DateTime -> DateTimePromptHost(request)
    }
}

@Composable
private fun WebAlertDialog(request: WebPromptRequest.Alert) {
    BrowAlertDialog(
        onDismissRequest = { request.dismiss() },
        title = request.prompt.title?.takeIf { it.isNotBlank() } ?: "Page Notice",
        confirmButton = {
            BrowPrimaryButton(text = "OK", onClick = { request.dismiss() })
        }
    ) {
        Text(
            text = request.prompt.message ?: "",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
    }
}

@Composable
private fun WebConfirmDialog(request: WebPromptRequest.Confirm) {
    BrowAlertDialog(
        onDismissRequest = { request.dismiss() },
        title = request.prompt.title?.takeIf { it.isNotBlank() } ?: "Confirm",
        confirmButton = {
            BrowPrimaryButton(text = "OK", onClick = { request.confirm(true) })
        },
        dismissButton = {
            TextButton(onClick = { request.confirm(false) }) {
                Text("Cancel", color = TextSecondary)
            }
        }
    ) {
        Text(
            text = request.prompt.message ?: "",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
    }
}

@Composable
private fun WebTextInputDialog(request: WebPromptRequest.TextInput) {
    var value by remember(request.id) { mutableStateOf(request.prompt.defaultValue ?: "") }
    BrowAlertDialog(
        onDismissRequest = { request.dismiss() },
        title = request.prompt.title?.takeIf { it.isNotBlank() } ?: "Input Required",
        confirmButton = {
            BrowPrimaryButton(text = "OK", onClick = { request.confirm(value) })
        },
        dismissButton = {
            TextButton(onClick = { request.dismiss() }) {
                Text("Cancel", color = TextSecondary)
            }
        }
    ) {
        if (!request.prompt.message.isNullOrBlank()) {
            Text(
                text = request.prompt.message!!,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(Modifier.height(10.dp))
        }
        BrowTextField(
            value = value,
            onValueChange = { value = it },
            placeholder = "Enter value"
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WebColorPickerDialog(request: WebPromptRequest.ColorPicker) {
    var hex by remember(request.id) {
        mutableStateOf(request.prompt.defaultValue?.takeIf { it.isNotBlank() } ?: "#4F8CFF")
    }
    val parsedColor = remember(hex) { parseHexColorOrNull(hex) }
    val isValid = parsedColor != null

    BrowAlertDialog(
        onDismissRequest = { request.dismiss() },
        title = request.prompt.title?.takeIf { it.isNotBlank() } ?: "Choose Color",
        confirmButton = {
            BrowPrimaryButton(
                text = "Apply",
                enabled = isValid,
                onClick = { if (isValid) request.confirm(hex.trim()) }
            )
        },
        dismissButton = {
            TextButton(onClick = { request.dismiss() }) {
                Text("Cancel", color = TextSecondary)
            }
        }
    ) {
        // Live color swatch preview
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(BrowRadius.md))
                .background(SurfaceElevated)
                .border(1.dp, SurfaceBorder, RoundedCornerShape(BrowRadius.md))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(BrowRadius.sm))
                    .background(parsedColor ?: SurfaceHover)
                    .border(1.dp, SurfaceBorder, RoundedCornerShape(BrowRadius.sm))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isValid) hex.trim().uppercase(Locale.US) else "Invalid hex color",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Pick a swatch below or enter #RRGGBB",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Curated quick swatches
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            PRESET_HEX_COLORS.forEach { preset ->
                val c = parseHexColorOrNull(preset) ?: Color.White
                val isSelected = hex.equals(preset, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) AccentPrimary else SurfaceBorder,
                            shape = CircleShape
                        )
                        .clickable { hex = preset }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        BrowTextField(
            value = hex,
            onValueChange = { hex = it.take(7) },
            label = "Hex Color",
            placeholder = "#RRGGBB",
            isError = !isValid
        )
    }
}

private fun parseHexColorOrNull(raw: String): Color? {
    val clean = raw.trim()
    if (!clean.matches(Regex("^#[0-9a-fA-F]{6}$"))) return null
    return runCatching { Color(android.graphics.Color.parseColor(clean)) }.getOrNull()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoicePromptSheet(request: WebPromptRequest.Choice) {
    val prompt = request.prompt
    val isMultiple = prompt.type == GeckoSession.PromptDelegate.ChoicePrompt.Type.MULTIPLE

    val allRows = remember(request.id) {
        buildList {
            prompt.choices.forEach { choice ->
                val children = choice.items
                if (choice.separator) {
                    add(FlatChoiceRow(id = choice.id, label = "", isSeparator = true))
                } else if (children != null && children.isNotEmpty()) {
                    add(FlatChoiceRow(id = choice.id, label = choice.label, isHeader = true, disabled = choice.disabled))
                    children.forEach { child ->
                        if (child.separator) {
                            add(FlatChoiceRow(id = child.id, label = "", isSeparator = true))
                        } else {
                            add(
                                FlatChoiceRow(
                                    id = child.id,
                                    label = child.label,
                                    disabled = child.disabled || choice.disabled,
                                    selected = child.selected,
                                    indent = true
                                )
                            )
                        }
                    }
                } else {
                    add(
                        FlatChoiceRow(
                            id = choice.id,
                            label = choice.label,
                            disabled = choice.disabled,
                            selected = choice.selected
                        )
                    )
                }
            }
        }
    }

    var selectedIds by remember(request.id) {
        mutableStateOf(allRows.filter { !it.isHeader && !it.isSeparator && it.selected }.map { it.id }.toSet())
    }
    var searchQuery by remember(request.id) { mutableStateOf("") }
    val showSearch = allRows.count { !it.isHeader && !it.isSeparator } >= 10
    val filteredRows = remember(allRows, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) allRows else allRows.filter { !it.isSeparator && !it.isHeader && it.label.lowercase().contains(q) }
    }

    BrowBottomSheet(onDismissRequest = { request.dismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(if (showSearch) 0.72f else 0.56f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BrowSheetHeader(
                title = prompt.title?.takeIf { it.isNotBlank() } ?: "Select Option",
                subtitle = prompt.message?.takeIf { it.isNotBlank() },
                onClose = { request.dismiss() }
            )

            if (showSearch) {
                BrowTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = "Search options...",
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(18.dp))
                    }
                )
            }

            if (filteredRows.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching options",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextTertiary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Index-safe keys prevent LazyColumn duplicate-key crash on blank/duplicate HTML option ids
                    itemsIndexed(filteredRows, key = { idx, row -> "${idx}_${row.id}" }) { _, row ->
                        when {
                            row.isSeparator -> BrowDivider(modifier = Modifier.padding(vertical = 4.dp))
                            row.isHeader -> {
                                Text(
                                    text = row.label.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextTertiary,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)
                                )
                            }
                            else -> {
                                val isChecked = row.id in selectedIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(BrowRadius.md))
                                        .background(if (isChecked) AccentPrimary.copy(alpha = 0.14f) else SurfaceElevated)
                                        .border(
                                            1.dp,
                                            if (isChecked) AccentPrimary.copy(alpha = 0.55f) else SurfaceBorder,
                                            RoundedCornerShape(BrowRadius.md)
                                        )
                                        .clickable(enabled = !row.disabled) {
                                            if (isMultiple) {
                                                selectedIds = if (isChecked) selectedIds - row.id else selectedIds + row.id
                                            } else {
                                                request.confirmSingle(row.id)
                                            }
                                        }
                                        .padding(
                                            start = if (row.indent) 20.dp else 12.dp,
                                            end = 12.dp,
                                            top = 10.dp,
                                            bottom = 10.dp
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (isMultiple) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = null,
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = AccentPrimary,
                                                uncheckedColor = TextTertiary
                                            )
                                        )
                                    }
                                    Text(
                                        text = row.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = when {
                                            row.disabled -> TextTertiary
                                            isChecked -> TextPrimary
                                            else -> TextPrimary
                                        },
                                        fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!isMultiple && isChecked) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = AccentPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isMultiple) {
                BrowPrimaryButton(
                    text = "Done (${selectedIds.size})",
                    onClick = { request.confirmMultiple(selectedIds.toTypedArray()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun DateTimePromptHost(request: WebPromptRequest.DateTime) {
    val context = LocalContext.current
    val prompt = request.prompt
    val type = prompt.type

    when (type) {
        GeckoSession.PromptDelegate.DateTimePrompt.Type.DATE -> {
            DisposableEffect(request.id) {
                val cal = Calendar.getInstance()
                val parts = prompt.defaultValue?.split("-")
                if (parts != null && parts.size >= 3) {
                    parts[0].toIntOrNull()?.let { cal.set(Calendar.YEAR, it) }
                    parts[1].toIntOrNull()?.let { cal.set(Calendar.MONTH, (it - 1).coerceIn(0, 11)) }
                    parts[2].take(2).toIntOrNull()?.let { cal.set(Calendar.DAY_OF_MONTH, it) }
                }
                var handled = false
                val dialog = DatePickerDialog(
                    context,
                    android.R.style.Theme_DeviceDefault_Dialog_Alert,
                    { _, year, month, day ->
                        handled = true
                        request.confirm(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day))
                    },
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH)
                )
                dialog.setOnCancelListener { if (!handled) request.dismiss() }
                dialog.setOnDismissListener { if (!handled) request.dismiss() }
                dialog.show()
                onDispose { if (dialog.isShowing) dialog.dismiss() }
            }
        }

        GeckoSession.PromptDelegate.DateTimePrompt.Type.TIME -> {
            DisposableEffect(request.id) {
                val cal = Calendar.getInstance()
                val parts = prompt.defaultValue?.split(":")
                if (parts != null && parts.size >= 2) {
                    parts[0].toIntOrNull()?.let { cal.set(Calendar.HOUR_OF_DAY, it) }
                    parts[1].take(2).toIntOrNull()?.let { cal.set(Calendar.MINUTE, it) }
                }
                var handled = false
                val is24Hour = DateFormat.is24HourFormat(context)
                val dialog = TimePickerDialog(
                    context,
                    android.R.style.Theme_DeviceDefault_Dialog_Alert,
                    { _, hour, minute ->
                        handled = true
                        request.confirm(String.format(Locale.US, "%02d:%02d", hour, minute))
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    is24Hour
                )
                dialog.setOnCancelListener { if (!handled) request.dismiss() }
                dialog.setOnDismissListener { if (!handled) request.dismiss() }
                dialog.show()
                onDispose { if (dialog.isShowing) dialog.dismiss() }
            }
        }

        else -> {
            var value by remember(request.id) { mutableStateOf(prompt.defaultValue ?: "") }
            val trimmed = value.trim()
            val hint = when (type) {
                GeckoSession.PromptDelegate.DateTimePrompt.Type.MONTH -> "YYYY-MM"
                GeckoSession.PromptDelegate.DateTimePrompt.Type.WEEK -> "YYYY-Www"
                else -> "YYYY-MM-DDTHH:MM"
            }
            BrowAlertDialog(
                onDismissRequest = { request.dismiss() },
                title = prompt.title?.takeIf { it.isNotBlank() } ?: "Enter Date / Time",
                confirmButton = {
                    BrowPrimaryButton(
                        text = "Set",
                        enabled = trimmed.isNotEmpty(),
                        onClick = { if (trimmed.isNotEmpty()) request.confirm(trimmed) }
                    )
                },
                dismissButton = {
                    TextButton(onClick = { request.dismiss() }) {
                        Text("Cancel", color = TextSecondary)
                    }
                }
            ) {
                BrowTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = hint,
                    placeholder = hint
                )
            }
        }
    }
}
