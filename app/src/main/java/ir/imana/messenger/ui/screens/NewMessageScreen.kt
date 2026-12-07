package ir.imana.messenger.ui.screens

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.imana.messenger.util.PhoneNumbers

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewMessageScreen(
    onBack: () -> Unit,
    onStart: (List<String>) -> Unit,
    vm: ContactsViewModel = viewModel(),
) {
    val contacts by vm.contacts.collectAsState()
    val query by vm.query.collectAsState()
    val selected = remember { mutableStateListOf<String>() }

    val typed = query.trim()
    val typedIsNumber = typed.filter { it.isDigit() }.length >= 4

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("پیام جدید", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "بازگشت")
                    }
                },
            )
        },
        bottomBar = {
            if (selected.isNotEmpty()) {
                Surface(shadowElevation = 8.dp) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${PhoneNumbers.toPersianDigits(selected.size.toString())} گیرنده انتخاب شد",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = { onStart(selected.toList()) }) {
                            Icon(Icons.Filled.Check, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("ادامه")
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            TextField(
                value = query,
                onValueChange = { vm.query.value = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                placeholder = { Text("نام مخاطب یا شماره") },
                leadingIcon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
                singleLine = true,
            )

            if (typedIsNumber) {
                val number = PhoneNumbers.canonical(typed)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (!selected.contains(number)) selected.add(number)
                            vm.query.value = ""
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(number, number, size = 40)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("ارسال به این شماره", style = MaterialTheme.typography.titleSmall)
                        Text(
                            PhoneNumbers.toPersianDigits(number),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (selected.isNotEmpty()) {
                Text(
                    "گیرندگان: " + selected.joinToString("، ") { PhoneNumbers.toPersianDigits(it) },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            if (contacts.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "مخاطبی نیست؛ شماره را دستی وارد کنید",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(contacts, key = { it.normalized }) { contact ->
                        val checked = selected.contains(contact.number) ||
                            selected.any { PhoneNumbers.sameNumber(it, contact.number) }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) {
                                        selected.removeAll {
                                            PhoneNumbers.sameNumber(it, contact.number)
                                        }
                                    } else {
                                        selected.add(contact.number)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Start,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Spacer(Modifier.width(4.dp))
                            Avatar(contact.name, contact.normalized, size = 38)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(contact.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    PhoneNumbers.toPersianDigits(contact.number),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
