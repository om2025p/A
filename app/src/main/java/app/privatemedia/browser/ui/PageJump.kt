package app.privatemedia.browser.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Small page badge that only shows while the grid is scrolling. Tapping it opens a
 * compact page picker, so the control stays out of the way when it is not needed.
 */
@Composable
fun PageJumpChip(
    currentPage: Int,
    scrolling: Boolean,
    perPage: Int,
    onJump: suspend (Int) -> String?,
    onJumped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(false) }
    var showDialog by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(scrolling) {
        if (scrolling) {
            visible = true
        } else {
            delay(1600)
            visible = false
        }
    }

    fun jump(page: Int) {
        if (page < 1 || busy) return
        scope.launch {
            busy = true
            error = null
            val result = onJump(page)
            busy = false
            if (result == null) {
                showDialog = false
                input = ""
                onJumped()
            } else {
                error = result
            }
        }
    }

    AnimatedVisibility(
        visible = visible || showDialog,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable {
                    input = currentPage.toString()
                    error = null
                    showDialog = true
                }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Icon(
                Icons.Default.List,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "صفحهٔ $currentPage",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showDialog) {
        Dialog(onDismissRequest = { if (!busy) showDialog = false }) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("پرش به صفحه", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "صفحهٔ فعلی: $currentPage — هر صفحه $perPage مورد",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = { jump(currentPage - 1) },
                            enabled = currentPage > 1 && !busy,
                        ) {
                            Icon(Icons.Default.KeyboardArrowRight, contentDescription = "صفحهٔ قبلی")
                        }
                        OutlinedTextField(
                            value = input,
                            onValueChange = { value -> input = value.filter { it.isDigit() }.take(4) },
                            label = { Text("شماره") },
                            singleLine = true,
                            isError = error != null,
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = {
                                jump(input.toIntOrNull() ?: 0)
                            }),
                        )
                        IconButton(
                            onClick = { jump(currentPage + 1) },
                            enabled = !busy,
                        ) {
                            Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "صفحهٔ بعدی")
                        }
                    }
                    error?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { showDialog = false }, enabled = !busy) {
                            Text("بستن")
                        }
                        Button(
                            onClick = { jump(input.toIntOrNull() ?: 0) },
                            enabled = !busy,
                        ) {
                            if (busy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text("برو")
                            }
                        }
                    }
                }
            }
        }
    }
}
