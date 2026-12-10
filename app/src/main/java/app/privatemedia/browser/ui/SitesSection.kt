package app.privatemedia.browser.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.privatemedia.browser.core.Sites

@Composable
fun SitesSection(modifier: Modifier = Modifier) {
    val sites = Sites.items
    val activeId = Sites.activeId

    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        sites.forEach { site ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { Sites.select(site.id) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = site.id == activeId,
                    onClick = { Sites.select(site.id) },
                )
                Column(Modifier.weight(1f)) {
                    Text(site.name, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        site.url,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (sites.size > 1) {
                    IconButton(onClick = { Sites.remove(site.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "حذف سایت")
                    }
                }
            }
        }

        OutlinedTextField(
            value = url,
            onValueChange = {
                url = it
                message = ""
            },
            label = { Text("نشانی سایت جدید") },
            placeholder = { Text("https://example.com") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("نام (اختیاری)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                val error = Sites.add(name, url)
                if (error == null) {
                    message = "سایت اضافه شد."
                    url = ""
                    name = ""
                } else {
                    message = error
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("افزودن سایت") }

        if (message.isNotBlank()) {
            Text(message, style = MaterialTheme.typography.labelSmall)
        }
        Text(
            "با انتخاب هر سایت، همان سایت در تب خانه باز می‌شود. هر سایت آخرین صفحه و موقعیت اسکرول خودش را نگه می‌دارد.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
