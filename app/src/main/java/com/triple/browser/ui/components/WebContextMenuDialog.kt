package com.triple.browser.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.triple.browser.data.WebContextMenuRequest

@Composable
fun WebContextMenuDialog(
    request: WebContextMenuRequest?,
    onOpenInBrowser: (String) -> Unit,
    onCopyLink: (String) -> Unit,
    onSaveImage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (request == null) return
    val linkUrl = request.linkUrl?.takeIf { it.isNotBlank() }
    val imageUrl = request.imageUrl?.takeIf { it.isNotBlank() }
    val preview = linkUrl ?: imageUrl ?: return

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = preview,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (linkUrl != null) {
                    ContextMenuRow(
                        label = stringResource(R.string.action_open_in_browser),
                        iconRes = R.drawable.ic_open_in_browser,
                        testTag = "context_open_browser",
                        onClick = {
                            onDismiss()
                            onOpenInBrowser(linkUrl)
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ContextMenuRow(
                        label = stringResource(R.string.action_copy_link),
                        iconRes = R.drawable.ic_link,
                        testTag = "context_copy_link",
                        onClick = {
                            onDismiss()
                            onCopyLink(linkUrl)
                        }
                    )
                }
                if (imageUrl != null) {
                    if (linkUrl != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    ContextMenuRow(
                        label = stringResource(R.string.action_save_image),
                        iconRes = R.drawable.ic_open_in_browser,
                        testTag = "context_save_image",
                        onClick = {
                            onDismiss()
                            onSaveImage(imageUrl)
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@Composable
private fun ContextMenuRow(
    label: String,
    iconRes: Int,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
