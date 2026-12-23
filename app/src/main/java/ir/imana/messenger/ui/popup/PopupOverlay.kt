package ir.imana.messenger.ui.popup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.imana.messenger.popup.PopupTimer
import ir.imana.messenger.util.PhoneNumbers
import kotlinx.coroutines.delay

private val RingActive = Color(0xFF38BDF8)
private val RingPaused = Color(0xFFF59E0B)
private val AvatarPalette = listOf(
    Color(0xFFF9A8D4), Color(0xFF93C5FD), Color(0xFFFCD34D),
    Color(0xFFC4B5FD), Color(0xFF86EFAC), Color(0xFF67E8F9), Color(0xFFFCA5A5),
)

private fun avatarColor(seed: String): Color =
    AvatarPalette[Math.floorMod(seed.hashCode(), AvatarPalette.size)]

@Composable
fun PopupOverlay(
    name: String?,
    address: String,
    body: String,
    timeLabel: String,
    closeSeconds: Int,
    onSend: (String) -> Unit,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val timer = remember(closeSeconds, address, body) { PopupTimer(closeSeconds) }
    var remaining by remember(timer) { mutableStateOf(timer.remaining) }
    var paused by remember(timer) { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }

    LaunchedEffect(timer) {
        while (!timer.finished) {
            delay(1_000)
            remaining = timer.tick()
            if (timer.finished) onDismiss()
        }
    }

    LaunchedEffect(text) {
        val busy = text.isNotEmpty()
        timer.pause(busy)
        paused = busy
    }

    val compact = LocalConfiguration.current.screenHeightDp < 700
    val title = name?.takeIf { it.isNotBlank() } ?: PhoneNumbers.toEnglishDigits(address)
    val fraction = if (timer.manual || timer.total == 0) 0f else
        (remaining.toFloat() / timer.total.toFloat()).coerceIn(0f, 1f)

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xE6172B44), Color(0xF4070B12)),
                ),
            ),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = if (compact) 18.dp else 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0x2E2F7FD8),
                ) {
                    Text(
                        "پیام جدید",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFB9D6F2),
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "بستن",
                        tint = Color(0xFFC9DCEE),
                    )
                }
            }

            Spacer(Modifier.height(if (compact) 10.dp else 24.dp))

            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(if (compact) 104.dp else 128.dp)) {
                    val stroke = 4.dp.toPx()
                    drawCircle(
                        color = Color(0x1FFFFFFF),
                        radius = size.minDimension / 2 - stroke,
                        style = Stroke(stroke),
                    )
                    if (!timer.manual && fraction > 0f) {
                        drawArc(
                            color = if (paused) RingPaused else RingActive,
                            startAngle = -90f,
                            sweepAngle = 360f * fraction,
                            useCenter = false,
                            topLeft = Offset(stroke, stroke),
                            size = androidx.compose.ui.geometry.Size(
                                size.width - stroke * 2,
                                size.height - stroke * 2,
                            ),
                            style = Stroke(stroke, cap = StrokeCap.Round),
                        )
                    }
                }
                Box(
                    Modifier
                        .size(if (compact) 74.dp else 94.dp)
                        .background(avatarColor(address), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        title.take(1),
                        fontSize = if (compact) 28.sp else 34.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF08111D),
                    )
                }
            }

            Spacer(Modifier.height(if (compact) 8.dp else 14.dp))

            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFEEF5FD),
                textAlign = TextAlign.Center,
            )
            Text(
                PhoneNumbers.toEnglishDigits(address),
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF8FB0D1),
            )

            Spacer(Modifier.height(if (compact) 10.dp else 18.dp))

            // پیام بلند باید اسکرول شود، وگرنه کادر پاسخ و دکمه‌ها از صفحه بیرون
            // می‌زنند. کارت بالای فضای آزاد می‌نشیند و پاسخ همیشه پایین می‌ماند.
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0x14FFFFFF),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                ) {
                    Column(
                        Modifier
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFFEEF5FD),
                            lineHeight = 26.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF7F97B2),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.End,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("پاسخ سریع…") },
                singleLine = true,
                shape = RoundedCornerShape(26.dp),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            if (text.isNotBlank()) {
                                onSend(text.trim())
                                text = ""
                            }
                        },
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = "ارسال", tint = Color(0xFF2F7FD8))
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (text.isNotBlank()) {
                            onSend(text.trim())
                            text = ""
                        }
                    },
                ),
            )

            Spacer(Modifier.height(10.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("بستن")
                }
                Button(onClick = onOpen, modifier = Modifier.weight(1.2f)) {
                    Text("باز کردن گفتگو")
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                when {
                    timer.manual -> "بستن دستی — تا خودت نبندی می‌ماند"
                    paused -> "شمارش متوقف شد — در حال نوشتن"
                    else -> "بستن خودکار تا " + PersianDigits(remaining) + " ثانیه"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (paused) RingPaused else Color(0xFF7F97B2),
            )
        }
    }
}

private fun PersianDigits(value: Int): String =
    PhoneNumbers.toPersianDigits(value.toString())
