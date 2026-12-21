package com.silentchaos.holdon.ui

import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.silentchaos.holdon.safety.SafetyRepository
import com.silentchaos.holdon.safety.TrustedContact
import com.silentchaos.holdon.ui.Components.SectionTitle
import com.silentchaos.holdon.ui.Components.SettingsCard
import com.silentchaos.holdon.ui.Components.TopBarSettingScreen
import com.silentchaos.holdon.ui.viewmodel.SmartSafetyViewModel

/**
 * Who gets told when a safety check goes unanswered.
 *
 * Contacts can be typed in by hand or picked from the phone book. The picker
 * uses `ACTION_PICK` on the phone-number table, which hands back a single
 * contact the app may read **without holding READ_CONTACTS** — so HoldOn never
 * asks for access to the whole address book.
 */
@Composable
fun TrustedContactsScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val viewModel: SmartSafetyViewModel = viewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var editing by remember { mutableStateOf<TrustedContact?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var pendingName by remember { mutableStateOf("") }
    var pendingPhone by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<TrustedContact?>(null) }

    val pickContact = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    pendingName = cursor.getString(0) ?: ""
                    pendingPhone = cursor.getString(1) ?: ""
                }
            }
        }
        if (pendingPhone.isNotBlank()) {
            editing = null
            showEditor = true
        }
    }

    Scaffold(
        topBar = {
            TopBarSettingScreen(
                onBackClick = onBackClick,
                screenWidth = configuration.screenWidthDp,
                screenHeight = configuration.screenHeightDp,
                title = "Trusted contacts"
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsCard {
                Text(
                    "Who to tell if you don't answer",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Up to ${SafetyRepository.MAX_CONTACTS} people. They're stored only on this " +
                            "phone — HoldOn has no account and no server, so nobody is contacted " +
                            "until an alert is actually sent, and nothing is uploaded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                )
            }

            if (state.contacts.isEmpty()) {
                SettingsCard {
                    Text("No contacts yet", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Without one, a missed check-in can only be recorded in your history — " +
                                "there's nobody for HoldOn to reach.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }

            state.contacts.forEach { contact ->
                SettingsCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Person, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                contact.displayName,
                                style = MaterialTheme.typography.bodyLarge
                                    .copy(fontWeight = FontWeight.Medium)
                            )
                            Text(
                                listOfNotNull(
                                    contact.phoneNumber.ifBlank { null },
                                    contact.relationship.ifBlank { null }
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                        IconButton(onClick = {
                            editing = contact
                            pendingName = contact.name
                            pendingPhone = contact.phoneNumber
                            showEditor = true
                        }) { Icon(Icons.Default.Edit, "Edit") }
                        IconButton(onClick = { confirmDelete = contact }) {
                            Icon(Icons.Default.Delete, "Remove")
                        }
                    }
                }
            }

            if (state.canAddContact) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            pendingName = ""
                            pendingPhone = ""
                            pickContact.launch(
                                Intent(
                                    Intent.ACTION_PICK,
                                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PersonAdd, null)
                        Spacer(Modifier.width(8.dp))
                        Text("From contacts")
                    }
                    OutlinedButton(
                        onClick = {
                            editing = null
                            pendingName = ""
                            pendingPhone = ""
                            showEditor = true
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Type manually") }
                }
            } else {
                Text(
                    "That's the maximum of ${SafetyRepository.MAX_CONTACTS}. Remove one to add " +
                            "someone else.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }

            SectionTitle("How they'll be contacted")
            SettingsCard {
                Text(
                    "HoldOn writes the message and opens your own messaging app with it ready " +
                            "to send — you press send. It does not have permission to send texts " +
                            "by itself, which also means it can't send one while your phone is in " +
                            "your pocket. An alert waits on your lock screen until you tap it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showEditor) {
        val valid = pendingPhone.filter { it.isDigit() }.length >= 6
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (editing == null) "Add a contact" else "Edit contact") },
            text = {
                Column {
                    OutlinedTextField(
                        value = pendingName,
                        onValueChange = { pendingName = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pendingPhone,
                        onValueChange = { pendingPhone = it },
                        label = { Text("Phone number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Include the country code if they're not on your network's home " +
                                "country, e.g. +91.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = valid,
                    onClick = {
                        viewModel.saveContact(
                            existingId = editing?.id,
                            name = pendingName,
                            phone = pendingPhone,
                            relationship = editing?.relationship ?: ""
                        )
                        showEditor = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) { Text("Cancel") }
            }
        )
    }

    confirmDelete?.let { contact ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Remove ${contact.displayName}?") },
            text = {
                Text(
                    "They won't be told anything if you miss a check-in. You can add them " +
                            "again at any time."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeContact(contact.id)
                    confirmDelete = null
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Keep") }
            }
        )
    }
}
