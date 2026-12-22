package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ContactRecordingRuleEntity
import com.example.data.model.ContactAccount
import com.example.data.model.DialerContact
import com.example.ui.components.ContactAvatar
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SilentRecordBadge
import com.example.ui.components.SwipeCallMessageRow
import com.example.ui.theme.CallAcceptEmerald
import com.example.ui.theme.CallEndCrimson
import com.example.ui.theme.CallMissedAmber
import com.example.ui.theme.RecordDotRed

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContactsScreen(
    contacts: List<DialerContact>,
    contactAccounts: List<ContactAccount>,
    activeAccountKey: String,
    defaultAccountKey: String,
    autoRecordNumbers: Set<String>,
    autoRecordRules: List<ContactRecordingRuleEntity>,
    blockedNumbersSet: Set<String>,
    recordedCounts: Map<String, Int>,
    hasContactsPermission: Boolean,
    onSelectAccount: (String) -> Unit,
    onSetDefaultAccount: (String) -> Unit,
    onCall: (String) -> Unit,
    onMessage: (String) -> Unit,
    onToggleAutoRecord: (String, String, Boolean) -> Unit,
    onOpenContact: (DialerContact) -> Unit,
    onOpenNumberDetail: (String, String?) -> Unit,
    onGrantPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddRuleDialog by remember { mutableStateOf(false) }

    val customRules = remember(contacts, autoRecordRules) {
        val contactNorms = contacts.map { it.normalizedNumber }.toSet()
        autoRecordRules.filter { it.autoRecord && it.normalizedNumber !in contactNorms }
    }
    val favorites = remember(contacts) {
        contacts.filter { it.isStarred }
    }

    androidx.compose.foundation.layout.Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Contact-wise auto-record header summary
            item(key = "auto_rec_summary") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FiberManualRecord,
                            contentDescription = null,
                            tint = RecordDotRed,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Contact-wise Silent Auto-Record",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${autoRecordNumbers.size} contact${if (autoRecordNumbers.size == 1) "" else "s"} set to record automatically (no announcement)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = { showAddRuleDialog = true },
                            modifier = Modifier.testTag("add_auto_record_rule_button"),
                        ) {
                            Text("Add Rule")
                        }
                    }
                }
            }

            // Account filter chips (Gmail / Device / SIM) with default pinning
            if (hasContactsPermission && contactAccounts.size > 1) {
                item(key = "account_filter_strip") {
                    val activeAccount = contactAccounts.firstOrNull { it.key == activeAccountKey }
                    val showSetDefault = activeAccount != null && activeAccountKey != defaultAccountKey

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp),
                        ) {
                            items(contactAccounts, key = { "acct_${it.key}" }) { account ->
                                val isSelected = account.key == activeAccountKey
                                val isDefault = account.key == defaultAccountKey
                                val chipLabel = if (account.isAll) {
                                    "All (${account.contactCount})"
                                } else {
                                    "${shortenAccountLabel(account.label)} (${account.contactCount})"
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .border(
                                            width = if (isSelected) 1.dp else 0.7.dp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                            },
                                            shape = RoundedCornerShape(50),
                                        )
                                        .clip(RoundedCornerShape(50))
                                        .combinedClickable(
                                            onClick = { onSelectAccount(account.key) },
                                            onLongClick = { onSetDefaultAccount(account.key) },
                                        )
                                        .testTag("contact_account_chip_${account.key}"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    ) {
                                        if (isDefault) {
                                            Icon(
                                                imageVector = Icons.Filled.PushPin,
                                                contentDescription = "Default account",
                                                tint = if (isSelected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(Modifier.width(5.dp))
                                        } else if (account.isGoogle) {
                                            Icon(
                                                imageVector = Icons.Filled.AccountCircle,
                                                contentDescription = null,
                                                tint = if (isSelected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(Modifier.width(5.dp))
                                        }
                                        Text(
                                            text = chipLabel,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            ),
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        if (showSetDefault && activeAccount != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Showing ${activeAccount.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { onSetDefaultAccount(activeAccount.key) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("contact_account_set_default_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PushPin,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Set as default",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (favorites.isNotEmpty()) {
                item(key = "favorites_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Favorites (${favorites.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp),
                        ) {
                            items(favorites, key = { "fav_${it.normalizedNumber}" }) { fav ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { onCall(fav.phoneNumber) }
                                        .testTag("favorite_chip_${fav.normalizedNumber}"),
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    ) {
                                        ContactAvatar(
                                            name = fav.displayName,
                                            fallbackNumber = fav.phoneNumber,
                                            size = 44.dp,
                                            showAutoRecordDot = fav.normalizedNumber in autoRecordNumbers,
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = fav.displayName.substringBefore(" "),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (customRules.isNotEmpty()) {
                item(key = "custom_rules_header") {
                    Text(
                        text = "Custom Auto-Record Numbers",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
                items(customRules, key = { "rule_${it.normalizedNumber}" }) { rule ->
                    val clipCount = recordedCounts[rule.normalizedNumber] ?: 0
                    val isBlocked = rule.normalizedNumber in blockedNumbersSet
                    ContactRowCard(
                        name = rule.displayName,
                        phoneNumber = rule.phoneNumber,
                        subtitle = if (clipCount > 0) "$clipCount recording${if (clipCount == 1) "" else "s"}" else "Custom rule",
                        isStarred = false,
                        isAutoRecord = rule.autoRecord,
                        isBlocked = isBlocked,
                        clipCount = clipCount,
                        onRowClick = { onOpenNumberDetail(rule.phoneNumber, rule.displayName) },
                        onCall = { onCall(rule.phoneNumber) },
                        onMessage = { onMessage(rule.phoneNumber) },
                    )
                }
            }

            if (!hasContactsPermission) {
                item(key = "contacts_permission_empty") {
                    EmptyStateView(
                        icon = Icons.Filled.Contacts,
                        title = "Contacts permission needed",
                        subtitle = "Allow contacts access to browse everyone and filter by Gmail or device account. You can also tap + to add a number rule now.",
                        actionLabel = "Grant Permissions",
                        onAction = onGrantPermission,
                    )
                }
            } else if (contacts.isEmpty()) {
                item(key = "contacts_empty") {
                    EmptyStateView(
                        icon = Icons.Filled.Contacts,
                        title = "No contacts found",
                        subtitle = if (activeAccountKey != ContactAccount.ALL_KEY) {
                            "No contacts matched in this account. Switch back to All to browse every contact."
                        } else {
                            "Device contacts matching your search will appear here."
                        },
                        actionLabel = if (activeAccountKey != ContactAccount.ALL_KEY) "Show All" else null,
                        onAction = if (activeAccountKey != ContactAccount.ALL_KEY) {
                            { onSelectAccount(ContactAccount.ALL_KEY) }
                        } else {
                            null
                        },
                    )
                }
            } else {
                val activeLabel = contactAccounts.firstOrNull { it.key == activeAccountKey }
                    ?.takeIf { !it.isAll }?.label
                item(key = "device_contacts_header") {
                    Text(
                        text = if (activeLabel != null) {
                            "$activeLabel (${contacts.size})"
                        } else {
                            "All Contacts (${contacts.size})"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
                items(contacts, key = { it.normalizedNumber }) { contact ->
                    val isAuto = contact.normalizedNumber in autoRecordNumbers
                    val isBlocked = contact.normalizedNumber in blockedNumbersSet
                    val clipCount = recordedCounts[contact.normalizedNumber] ?: 0
                    val subtitle = buildString {
                        append(contact.phoneNumber)
                        if (contact.phoneTypeLabel.isNotBlank()) {
                            append(" · ${contact.phoneTypeLabel}")
                        }
                    }
                    ContactRowCard(
                        name = contact.displayName,
                        phoneNumber = contact.phoneNumber,
                        subtitle = subtitle,
                        isStarred = contact.isStarred,
                        isAutoRecord = isAuto,
                        isBlocked = isBlocked,
                        clipCount = clipCount,
                        onRowClick = { onOpenContact(contact) },
                        onCall = { onCall(contact.phoneNumber) },
                        onMessage = { onMessage(contact.phoneNumber) },
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddRuleDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("contacts_add_rule_fab"),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "Add contact auto-record rule",
            )
        }
    }

    if (showAddRuleDialog) {
        AddAutoRecordRuleDialog(
            onDismiss = { showAddRuleDialog = false },
            onSave = { name, number ->
                onToggleAutoRecord(number, name.ifBlank { number }, true)
                showAddRuleDialog = false
            },
        )
    }
}

private fun shortenAccountLabel(label: String): String {
    return if (label.length > 22 && label.contains('@')) {
        val local = label.substringBefore('@')
        val domain = label.substringAfter('@')
        if (local.length > 14) "${local.take(12)}…@${domain.substringBefore('.')}" else "$local@${domain.substringBefore('.')}"
    } else {
        label
    }
}

@Composable
private fun ContactRowCard(
    name: String,
    phoneNumber: String,
    subtitle: String,
    isStarred: Boolean,
    isAutoRecord: Boolean,
    isBlocked: Boolean,
    clipCount: Int,
    onRowClick: () -> Unit,
    onCall: () -> Unit,
    onMessage: () -> Unit,
) {
    SwipeCallMessageRow(
        onSwipeCall = onCall,
        onSwipeMessage = onMessage,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onRowClick)
                .testTag("contact_row_${phoneNumber.filter { it.isDigit() }}"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                ContactAvatar(
                    name = name,
                    fallbackNumber = phoneNumber,
                    size = 44.dp,
                    showAutoRecordDot = isAutoRecord,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isStarred) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "Favorite contact",
                                tint = CallMissedAmber,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        if (clipCount > 0) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = "$clipCount recordings",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isBlocked) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.Block,
                                contentDescription = "Blocked",
                                tint = CallEndCrimson,
                                modifier = Modifier.size(14.dp),
                            )
                        } else if (isAutoRecord) {
                            Spacer(Modifier.width(6.dp))
                            SilentRecordBadge(text = "Auto")
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = onCall,
                    modifier = Modifier.testTag("contact_call_button_${phoneNumber.filter { it.isDigit() }}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = "Call $name",
                        tint = CallAcceptEmerald,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AddAutoRecordRuleDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Auto-Record Rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Calls matching this number will record silently with no announcement audio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Contact Name (optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_rule_name_input"),
                )
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text("Phone Number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_rule_number_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim(), number.trim()) },
                enabled = number.any { it.isDigit() },
                modifier = Modifier.testTag("add_rule_save_button"),
            ) {
                Text("Save Rule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
