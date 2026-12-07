package ir.imana.messenger.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import ir.imana.messenger.data.model.Message
import ir.imana.messenger.util.PhoneNumbers
import ir.imana.messenger.util.SearchWords
import ir.imana.messenger.util.TimeFormat

@Composable
fun ChatSearchDialog(
    messages: List<Message>,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val results = remember(messages, query) {
        val q = query.trim()
        if (q.length < 2) emptyList()
        else messages.filter { SearchWords.containsWord(it.body, q) }.reversed()
    }
    val marker = Color(0xFFFFF176)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("جستجو در این گفتگو") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("متن پیام…") },
                    singleLine = true,
                )
                if (query.trim().length >= 2) {
                    Text(
                        PhoneNumbers.toPersianDigits(results.size.toString()) + " نتیجه",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(results, key = { it.id }) { message ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(message.id) }
                                .padding(vertical = 8.dp),
                        ) {
                            Text(
                                highlight(snippetAround(message.body, query), query, marker),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                            )
                            Text(
                                TimeFormat.fullDateTime(message.date),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
    )
}
