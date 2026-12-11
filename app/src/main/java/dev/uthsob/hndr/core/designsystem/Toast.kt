package dev.uthsob.hndr.core.designsystem

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private class ToastVisuals(
    override val message: String,
    override val actionLabel: String?,
    override val duration: SnackbarDuration,
    val icon: ImageVector?,
) : SnackbarVisuals {
    override val withDismissAction = false
}

/** Replaces whatever toast is showing instead of queueing behind it. */
suspend fun SnackbarHostState.toast(
    message: String,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    duration: SnackbarDuration = if (actionLabel == null) SnackbarDuration.Short else SnackbarDuration.Long,
): SnackbarResult {
    currentSnackbarData?.dismiss()
    return showSnackbar(ToastVisuals(message, actionLabel, duration, icon))
}

@Composable
fun AppSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data -> Toast(data) }
}

@Composable
private fun Toast(data: SnackbarData) {
    val swipe = rememberSwipeToDismissBoxState(confirmValueChange = { if (it != SwipeToDismissBoxValue.Settled) data.dismiss(); true })
    SwipeToDismissBox(swipe, backgroundContent = {}, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            shadowElevation = 6.dp,
            modifier = Modifier.widthIn(max = 560.dp),
        ) {
            Row(Modifier.padding(start = 18.dp, end = 8.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                (data.visuals as? ToastVisuals)?.icon?.let {
                    Icon(it, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.inversePrimary)
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    data.visuals.message,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                )
                data.visuals.actionLabel?.let { label ->
                    TextButton(onClick = data::performAction) {
                        Text(label, color = MaterialTheme.colorScheme.inversePrimary, fontWeight = FontWeight.SemiBold)
                    }
                } ?: Spacer(Modifier.width(10.dp))
            }
        }
    }
}
