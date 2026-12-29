package com.brow.browser.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.sp
import com.brow.browser.engine.WebPromptRequest
import com.brow.browser.ui.theme.AccentGreen
import com.brow.browser.ui.theme.AccentPrimary
import com.brow.browser.ui.theme.SurfaceBorder
import com.brow.browser.ui.theme.SurfaceElevated
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary
import com.brow.browser.ui.theme.TextTertiary
import org.mozilla.geckoview.GeckoSession
import java.util.Calendar

private data class FlatChoiceRow(
    val id: String,
    val label: String,
    val isHeader: Boolean = false,
    val isSeparator: Boolean = false,
    val disabled: Boolean = false,
    val selected: Boolean = false,
    val indent: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebPromptHost(request: WebPromptRequest) {
    when (request) {
        is WebPromptRequest.Choice -> ChoicePromptSheet(request)
        is WebPromptRequest.Alert -> {
            AlertDialog(
                onDismissRequest = { request.dismiss() },
                containerColor = SurfaceSlate,
                title = {
                    Text(
                        text = request.prompt.title?.takeIf { it.isNotBlank() } ?: "Page Notice",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                },
                text = {
                    Text(
                        text = request.prompt.message ?: "",
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { request.dismiss() },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("OK", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
        is WebPromptRequest.Confirm -> {
            AlertDialog(
                onDismissRequest = { request.dismiss() },
                containerColor = SurfaceSlate,
                title = {
                    Text(
                        text = request.prompt.title?.takeIf { it.isNotBlank() } ?: "Confirm",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                },
                text = {
                    Text(
                        text = request.prompt.message ?: "",
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { request.confirm(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("OK", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { request.confirm(false) }) {
                        Text("Cancel", color = TextSecondary)
                    }
                }
            )
        }
        is WebPromptRequest.TextInput -> {
            var inputText by remember(request.id) { mutableStateOf(request.prompt.defaultValue ?: "") }
            AlertDialog(
                onDismissRequest = { request.dismiss() },
                containerColor = SurfaceSlate,
                title = {
                    Text(
                        text = request.prompt.title?.takeIf { it.isNotBlank() } ?: "Input Required",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val msg = request.prompt.message
                        if (!msg.isNullOrBlank()) {
                            Text(text = msg, color = TextSecondary, fontSize = 13.5.sp)
                        }
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { request.confirm(inputText) },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("OK", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { request.dismiss() }) {
                        Text("Cancel", color = TextSecondary)
                    }
                }
            )
        }
        is WebPromptRequest.DateTime -> DateTimePromptHost(request)
        is WebPromptRequest.ColorPicker -> {
            var hex by remember(request.id) { mutableStateOf(request.prompt.defaultValue ?: "#4F8CFF") }
            AlertDialog(
                onDismissRequest = { request.dismiss() },
                containerColor = SurfaceSlate,
                title = {
                    Text(
                        text = request.prompt.title?.takeIf { it.isNotBlank() } ?: "Choose Color",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                },
                text = {
                    OutlinedTextField(
                        value = hex,
                        onValueChange = { hex = it },
                        label = { Text("Hex color (e.g. #4F8CFF)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { request.confirm(hex.trim()) },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Apply", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { request.dismiss() }) {
                        Text("Cancel", color = TextSecondary)
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoicePromptSheet(request: WebPromptRequest.Choice) {
    val prompt = request.prompt
    val isMultiple = prompt.type == GeckoSession.PromptDelegate.ChoicePrompt.Type.MULTIPLE

    val flatRows = remember(request.id) {
        val out = mutableListOf<FlatChoiceRow>()
        fun appendChoices(arr: Array<GeckoSession.PromptDelegate.ChoicePrompt.Choice>?, indent: Boolean) {
            if (arr == null) return
            for (c in arr) {
                val children = c.items
                if (c.separator) {
                    out.add(FlatChoiceRow(id = "sep_${out.size}", label = "", isSeparator = true))
                } else if (children != null && children.isNotEmpty()) {
                    out.add(
                        FlatChoiceRow(
                            id = "grp_${c.id}_${out.size}",
                            label = c.label,
                            isHeader = true,
                            disabled = c.disabled
                        )
                    )
                    appendChoices(children, indent = true)
                } else {
                    out.add(
                        FlatChoiceRow(
                            id = c.id,
                            label = c.label,
                            disabled = c.disabled,
                            selected = c.selected,
                            indent = indent
                        )
                    )
                }
            }
        }
        appendChoices(prompt.choices, indent = false)
        out
    }

    val selectableCount = remember(flatRows) { flatRows.count { !it.isHeader && !it.isSeparator } }
    var searchQuery by remember(request.id) { mutableStateOf("") }
    var selectedIds by remember(request.id) {
        mutableStateOf(flatRows.filter { !it.isHeader && !it.isSeparator && it.selected }.map { it.id }.toSet())
    }

    val filteredRows = remember(flatRows, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) flatRows
        else flatRows.filter { !it.isHeader && !it.isSeparator && it.label.contains(q, ignoreCase = true) }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { request.dismiss() },
        sheetState = sheetState,
        containerColor = SurfaceSlate,
        scrimColor = Color.Black.copy(alpha = 0.6f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = prompt.title?.takeIf { it.isNotBlank() }
                        ?: prompt.message?.takeIf { it.isNotBlank() }
                        ?: if (isMultiple) "Select Options" else "Choose an Option",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(SurfaceElevated)
                        .clickable { request.dismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, "Close", tint = TextSecondary, modifier = Modifier.size(16.dp))
                }
            }

            // Show instant search box automatically for long lists (e.g. Country pickers!)
            if (selectableCount > 8) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search ($selectableCount options)...", color = TextTertiary, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search",
                                tint = TextSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { searchQuery = "" }
                            )
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filteredRows, key = { "${it.id}_${it.isHeader}_${it.isSeparator}" }) { row ->
                    when {
                        row.isSeparator -> {
                            HorizontalDivider(
                                color = SurfaceBorder,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        row.isHeader -> {
                            Text(
                                text = row.label,
                                color = TextTertiary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp)
                            )
                        }
                        else -> {
                            val isSel = row.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) AccentGreen.copy(alpha = 0.14f) else SurfaceElevated)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSel) AccentGreen.copy(alpha = 0.6f) else Color.Transparent,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable(enabled = !row.disabled) {
                                        if (isMultiple) {
                                            selectedIds = if (isSel) selectedIds - row.id else selectedIds + row.id
                                        } else {
                                            request.confirmSingle(row.id)
                                        }
                                    }
                                    .padding(
                                        start = if (row.indent) 20.dp else 12.dp,
                                        end = 12.dp,
                                        top = 12.dp,
                                        bottom = 12.dp
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = row.label,
                                    color = when {
                                        row.disabled -> TextTertiary
                                        isSel -> AccentGreen
                                        else -> TextPrimary
                                    },
                                    fontSize = 14.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                if (isMultiple) {
                                    Icon(
                                        imageVector = if (isSel) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (isSel) AccentGreen else TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else if (isSel) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = AccentGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isMultiple) {
                Button(
                    onClick = { request.confirmMultiple(selectedIds.toTypedArray()) },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text("Done (${selectedIds.size} selected)", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DateTimePromptHost(request: WebPromptRequest.DateTime) {
    val context = LocalContext.current
    val prompt = request.prompt
    val type = prompt.type

    if (type == GeckoSession.PromptDelegate.DateTimePrompt.Type.DATE) {
        DisposableEffect(request.id) {
            val cal = Calendar.getInstance()
            val parts = (prompt.defaultValue ?: "").split("-")
            if (parts.size == 3) {
                parts[0].toIntOrNull()?.let { cal.set(Calendar.YEAR, it) }
                parts[1].toIntOrNull()?.let { cal.set(Calendar.MONTH, (it - 1).coerceIn(0, 11)) }
                parts[2].toIntOrNull()?.let { cal.set(Calendar.DAY_OF_MONTH, it.coerceIn(1, 31)) }
            }
            var handled = false
            val dialog = DatePickerDialog(
                context,
                { _, year, month, day ->
                    handled = true
                    request.confirm(String.format("%04d-%02d-%02d", year, month + 1, day))
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            )
            dialog.setOnCancelListener {
                if (!handled) {
                    handled = true
                    request.dismiss()
                }
            }
            dialog.setOnDismissListener {
                if (!handled) {
                    handled = true
                    request.dismiss()
                }
            }
            dialog.show()
            onDispose {
                if (dialog.isShowing) dialog.dismiss()
            }
        }
    } else if (type == GeckoSession.PromptDelegate.DateTimePrompt.Type.TIME) {
        DisposableEffect(request.id) {
            val cal = Calendar.getInstance()
            val parts = (prompt.defaultValue ?: "").split(":")
            if (parts.size >= 2) {
                parts[0].toIntOrNull()?.let { cal.set(Calendar.HOUR_OF_DAY, it.coerceIn(0, 23)) }
                parts[1].toIntOrNull()?.let { cal.set(Calendar.MINUTE, it.coerceIn(0, 59)) }
            }
            var handled = false
            val dialog = TimePickerDialog(
                context,
                { _, hour, minute ->
                    handled = true
                    request.confirm(String.format("%02d:%02d", hour, minute))
                },
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                true
            )
            dialog.setOnCancelListener {
                if (!handled) {
                    handled = true
                    request.dismiss()
                }
            }
            dialog.setOnDismissListener {
                if (!handled) {
                    handled = true
                    request.dismiss()
                }
            }
            dialog.show()
            onDispose {
                if (dialog.isShowing) dialog.dismiss()
            }
        }
    } else {
        var value by remember(request.id) { mutableStateOf(prompt.defaultValue ?: "") }
        val hint = when (type) {
            GeckoSession.PromptDelegate.DateTimePrompt.Type.MONTH -> "YYYY-MM"
            GeckoSession.PromptDelegate.DateTimePrompt.Type.WEEK -> "YYYY-Www"
            else -> "YYYY-MM-DDTHH:mm"
        }
        AlertDialog(
            onDismissRequest = { request.dismiss() },
            containerColor = SurfaceSlate,
            title = {
                Text(
                    text = prompt.title?.takeIf { it.isNotBlank() } ?: "Select Date / Time",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text(hint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = { request.confirm(value.trim()) },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Set", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { request.dismiss() }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}
