package app.privatemedia.browser.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.foundation.layout.size
import app.privatemedia.browser.core.ColorBucket
import app.privatemedia.browser.core.Jalali

/**
 * Search entry that stays out of the way: a 40dp button while idle, a small result pill
 * while a query is active, and the full field plus filter chips in a bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenSearch(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    resultCount: Int,
    pending: Boolean = false,
    totalCount: Int? = null,
    scanning: Boolean = false,
    scannedPages: Int = 0,
    scannedItems: Int = 0,
    complete: Boolean = false,
    onStop: (() -> Unit)? = null,
    onMore: (() -> Unit)? = null,
    showHd: Boolean = false,
    showQuality: Boolean = false,
    showColors: Boolean = false,
    placeholder: String = "جستجوی سراسری در آرشیو",
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val digits = Jalali::toPersianDigits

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
            Column(horizontalAlignment = Alignment.End) {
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
                            buildString {
                                if (pending) {
                                    append("«جستجو» را بزنید")
                                } else {
                                    append(digits(resultCount.toString()))
                                    append(" نتیجه")
                                    if (scanning) append(" · ص ${digits(scannedPages.toString())}")
                                    else totalCount?.let { append(" از ${digits(it.toString())}") }
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                        IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "پاک‌کردن جستجو", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                if (scanning) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .size(width = 96.dp, height = 3.dp),
                        color = Color(0xFF4FC3F7),
                        trackColor = Color(0x55FFFFFF),
                    )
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
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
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
                            onSearch()
                            open = false
                        }),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focus),
                    )
                    Button(
                        onClick = {
                            keyboard?.hide()
                            onSearch()
                            open = false
                        },
                        modifier = Modifier.padding(start = 8.dp),
                    ) { Text("جستجو") }
                }

                if (showColors) {
                    Text(
                        "رنگ غالب عکس:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        ColorBucket.entries.forEach { bucket ->
                            ColorChip(bucket, query, onQueryChange)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToggleChip("ستاره‌دار", "star:", query, onQueryChange)
                    ToggleChip("دیدن در آینده", "saved:", query, onQueryChange)
                    if (showHd) ToggleChip("HD", "hd:", query, onQueryChange)
                }
                if (showQuality) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ToggleChip("HD", "quality:hd", query, onQueryChange)
                        ToggleChip("FHD", "quality:fhd", query, onQueryChange)
                        ToggleChip("4K", "quality:4k", query, onQueryChange)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToggleChip("بیش از ۳ دقیقه", "dur:>3m", query, onQueryChange)
                    ToggleChip("کمتر از ۱ دقیقه", "dur:<60", query, onQueryChange)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToggleChip("پرطرفدار", "likes:>50", query, onQueryChange)
                    ToggleChip("پربازدید", "views:>1000", query, onQueryChange)
                }

                Text(
                    "چند کلمه: همه باید باشند · \"عبارت دقیق\" · -کلمه برای حذف · dur:>90 · quality:fhd · color:قرمز · likes:>50 · views:>1000",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "تایپ کنید و «جستجو» را بزنید؛ جستجو با هر حرف شروع نمی‌شود. جستجوی رنگ، رنگ غالب هر عکس را از بندانگشتی حساب می‌کند و برای همین هر دور ۶۰۰ عکس اخیر را می‌بیند؛ برای ادامه «ادامه جستجو» را بزنید. نتیجه‌ها ذخیره می‌شوند و بار بعد سریع‌تر است.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        buildString {
                            append(digits(resultCount.toString()))
                            append(" نتیجه")
                            when {
                                scanning -> {
                                    append(" · صفحهٔ ")
                                    append(digits(scannedPages.toString()))
                                    append("، ")
                                    append(digits(scannedItems.toString()))
                                    append(" مورد بررسی‌شده")
                                }
                                totalCount != null -> append(" از ${digits(totalCount.toString())}")
                                complete -> append(" · کل آرشیو بررسی شد")
                                else -> append(" · ادامه بدهید")
                            }
                        },
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                    if (scanning && onStop != null) {
                        TextButton(onClick = onStop) { Text("توقف") }
                    } else if (!complete && onMore != null) {
                        TextButton(onClick = onMore) { Text("ادامه جستجو") }
                    }
                }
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

@Composable
private fun ColorChip(bucket: ColorBucket, query: String, onChange: (String) -> Unit) {
    val token = "color:${bucket.label}"
    val active = query.split(' ').any { it.trim() == token }
    FilterChip(
        selected = active,
        onClick = {
            val parts = query.split(' ').filter { it.isNotBlank() && !it.startsWith("color:") }.toMutableList()
            onChange((if (active) parts else parts + token).joinToString(" "))
        },
        label = { Text(bucket.label) },
        leadingIcon = {
            Canvas(Modifier.size(12.dp)) {
                drawCircle(Color(bucket.swatch))
            }
        },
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
