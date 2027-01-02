package com.brow.browser.ui.dashboard

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.brow.browser.data.SavedSiteEntity
import com.brow.browser.ui.components.BrowAlertDialog
import com.brow.browser.ui.components.BrowConfirmDialog
import com.brow.browser.ui.components.BrowPrimaryButton
import com.brow.browser.ui.components.BrowTextField
import com.brow.browser.ui.theme.AccentRed
import com.brow.browser.ui.theme.TextSecondary

/**
 * Shared Add Shortcut dialog used by Dashboard.
 */
@Composable
fun AddShortcutDialog(
    onAdd: (url: String, name: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    val trimmedUrl = url.trim()

    BrowAlertDialog(
        onDismissRequest = onDismiss,
        title = "New Shortcut",
        confirmButton = {
            BrowPrimaryButton(
                text = "Add",
                enabled = trimmedUrl.isNotEmpty(),
                onClick = {
                    if (trimmedUrl.isNotEmpty()) {
                        onAdd(trimmedUrl, name.trim())
                        onDismiss()
                    }
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    ) {
        BrowTextField(
            value = url,
            onValueChange = { url = it },
            label = "Site URL",
            placeholder = "https://example.com"
        )
        Spacer(Modifier.height(10.dp))
        BrowTextField(
            value = name,
            onValueChange = { name = it },
            label = "Display name (optional)",
            placeholder = "My Favorite Site"
        )
    }
}

/**
 * Shared Edit Shortcut dialog (deduplicated across DashboardScreen and ShortcutSliderSheet)
 * with blank-input validation and confirmation before permanently deleting a shortcut & its lists.
 */
@Composable
fun EditShortcutDialog(
    site: SavedSiteEntity,
    onSave: (newName: String, newUrl: String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(site.id) { mutableStateOf(site.displayName) }
    var url by remember(site.id) { mutableStateOf(site.homepageUrl) }
    var confirmDelete by remember { mutableStateOf(false) }
    val canSave = name.trim().isNotEmpty() && url.trim().isNotEmpty()

    BrowAlertDialog(
        onDismissRequest = onDismiss,
        title = "Edit Shortcut",
        confirmButton = {
            BrowPrimaryButton(
                text = "Save",
                enabled = canSave,
                onClick = {
                    if (canSave) {
                        onSave(name.trim(), url.trim())
                        onDismiss()
                    }
                }
            )
        },
        dismissButton = {
            TextButton(onClick = { confirmDelete = true }) {
                Text("Delete", color = AccentRed)
            }
        }
    ) {
        BrowTextField(
            value = name,
            onValueChange = { name = it },
            label = "Shortcut name"
        )
        Spacer(Modifier.height(10.dp))
        BrowTextField(
            value = url,
            onValueChange = { url = it },
            label = "Default URL"
        )
    }

    if (confirmDelete) {
        BrowConfirmDialog(
            title = "Delete \"${site.displayName}\"?",
            message = "This removes the shortcut along with all of its saved lists and links.",
            confirmLabel = "Delete",
            onConfirm = {
                confirmDelete = false
                onDelete()
                onDismiss()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}
