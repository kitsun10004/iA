package com.triple.browser.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.triple.browser.webview.JsDialogRequest

@Composable
fun JsDialogHost(
    request: JsDialogRequest?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (request == null) return

    when (request) {
        is JsDialogRequest.Alert -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(request.tabId.displayName) },
                text = { Text(request.message) },
                confirmButton = {
                    TextButton(onClick = { onConfirm("") }) {
                        Text("OK")
                    }
                }
            )
        }

        is JsDialogRequest.Confirm -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(request.tabId.displayName) },
                text = { Text(request.message) },
                confirmButton = {
                    TextButton(onClick = { onConfirm("") }) {
                        Text("OK")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                }
            )
        }

        is JsDialogRequest.Prompt -> {
            var inputValue by remember(request) { mutableStateOf(request.defaultValue) }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(request.tabId.displayName) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(request.message)
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = inputValue,
                            onValueChange = { inputValue = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onConfirm(inputValue) }) {
                        Text("OK")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
fun ClearTabDataDialog(
    tabName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clear $tabName data?") },
        text = {
            Text(
                text = "This clears cached files, form data, and history for $tabName and removes " +
                    "cookies from Android's WebView CookieManager. Because CookieManager is shared " +
                    "process-wide across Gemini, AI Studio, and Antigravity, clearing cookies may " +
                    "sign out your Google accounts in all three tabs.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = "Clear data",
                    color = MaterialTheme.colorScheme.error
                )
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
fun ClearAllDataDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clear all browsing data?") },
        text = {
            Text(
                text = "This clears cache, form data, history, WebStorage, and all shared " +
                    "CookieManager cookies across Gemini, AI Studio, and Antigravity. " +
                    "You will likely be signed out of Google accounts in all three tabs.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = "Clear all",
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
