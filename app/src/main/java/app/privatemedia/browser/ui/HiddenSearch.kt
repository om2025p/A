package app.privatemedia.browser.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.privatemedia.browser.core.Jalali
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions

/**
 * A search entry that stays out of the way: a 40dp button while idle, a small result pill
 * while a query is active, and the full field plus filter chips in a bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenSearch(
    query: String,
    onQueryChange: (String) -> Unit,
    resultCount: Int,
    totalCount: Int,
    modifier: Modifier = Modifier,
    showHd: Boolean = false,
    placeholder: String = "جستجو در موارد بارگذاری‌شده",
) {
    var open by remember { mutableStateOf(false) }

    Box(modifier) {
        if (query.isBlank()) {
            Surface(
                shape = CircleShape,
                color = Color(0xB3000000),
                modifier = Modifier
                    .size(40.dp)
                    .clickable { open = true },
            ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = "جستجو",
                    tint = Color.White,
                    modifier = Modifier.padding(9.dp),
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xCC000000),
                modifier = Modifier.clickable { open = true },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text(
                        "${Jalali.toPersianDigits(resultCount.toString())} از ${Jalali.toPersianDigits(totalCount.toString())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                    IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "پاک‌کردن جستجو", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }

    if (open) {
        val focus = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

        ModalBottomSheet(onDismissRequest = { open = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    placeholder = { Text(placeholder) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "پاک‌کردن")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        open = false
                    }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToggleChip("ستاره‌دار", "star:", query, onQueryChange)
                    ToggleChip("دیدن در آینده", "saved:", query, onQueryChange)
                    if (showHd) ToggleChip("HD", "hd:", query, onQueryChange)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToggleChip("بیش از ۳ دقیقه", "dur:>3m", query, onQueryChange)
                    ToggleChip("کمتر از ۱ دقیقه", "dur:<60", query, onQueryChange)
                }

                Text(
                    "چند کلمه: همه باید باشند · \"عبارت دقیق\" · -کلمه برای حذف · dur:>90 · dur:<2m",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "${Jalali.toPersianDigits(resultCount.toString())} نتیجه از ${Jalali.toPersianDigits(totalCount.toString())}",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun ToggleChip(label: String, token: String, query: String, onChange: (String) -> Unit) {
    val active = query.split(' ').any { it.trim() == token }
    FilterChip(
        selected = active,
        onClick = { onChange(toggleToken(query, token)) },
        label = { Text(label) },
    )
}

private fun toggleToken(query: String, token: String): String {
    val parts = query.split(' ').filter { it.isNotBlank() }.toMutableList()
    return if (parts.remove(token)) {
        parts.joinToString(" ")
    } else {
        (parts + token).joinToString(" ")
    }
}
