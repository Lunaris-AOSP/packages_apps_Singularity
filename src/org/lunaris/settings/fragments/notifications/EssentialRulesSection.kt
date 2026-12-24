/*
 * SPDX-FileCopyrightText: 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.settings.fragments.notifications

import android.app.NotificationChannel
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.settings.R
import com.android.settings.notification.NotificationBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val TAG = "EssentialRules"
private const val ESSENTIAL_RULES_KEY = "essential_rules"

private data class ChannelRule(val pkg: String, val id: String, val label: String)

private data class RulesState(
    val people: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val excludedKeywords: List<String> = emptyList(),
    val channels: List<ChannelRule> = emptyList(),
    val priorityConversations: Boolean = false,
    val skipOrganized: Boolean = true,
)

private fun JSONArray?.toStringList(): List<String> =
    (0 until (this?.length() ?: 0)).map { this!!.getString(it) }

private fun readRules(context: Context): RulesState {
    val json = Settings.Secure.getString(context.contentResolver, ESSENTIAL_RULES_KEY)
    if (json.isNullOrBlank()) return RulesState()
    return try {
        val root = JSONObject(json)
        val channels = root.optJSONArray("channels")
        RulesState(
            people = root.optJSONArray("people").toStringList(),
            keywords = root.optJSONArray("keywords").toStringList(),
            excludedKeywords = root.optJSONArray("excluded_keywords").toStringList(),
            channels = (0 until (channels?.length() ?: 0)).map {
                val channel = channels!!.getJSONObject(it)
                ChannelRule(
                    pkg = channel.getString("pkg"),
                    id = channel.getString("id"),
                    label = channel.getString("label"),
                )
            },
            priorityConversations = root.optBoolean("priority_conversations", false),
            skipOrganized = root.optBoolean("skip_organized", true),
        )
    } catch (e: JSONException) {
        Log.e(TAG, "Invalid essential rules", e)
        RulesState()
    }
}

private fun writeRules(context: Context, rules: RulesState) {
    val channels = JSONArray()
    rules.channels.forEach {
        channels.put(JSONObject().put("pkg", it.pkg).put("id", it.id).put("label", it.label))
    }
    val root = JSONObject()
        .put("people", JSONArray(rules.people))
        .put("keywords", JSONArray(rules.keywords))
        .put("excluded_keywords", JSONArray(rules.excludedKeywords))
        .put("channels", channels)
        .put("priority_conversations", rules.priorityConversations)
        .put("skip_organized", rules.skipOrganized)
    Settings.Secure.putString(context.contentResolver, ESSENTIAL_RULES_KEY, root.toString())
}

private fun loadChannels(context: Context, pkg: String): List<NotificationChannel> {
    val uid = try {
        context.packageManager.getPackageUid(pkg, 0)
    } catch (e: PackageManager.NameNotFoundException) {
        return emptyList()
    }
    return NotificationBackend().getGroups(pkg, uid).list
        .flatMap { it.channels }
        .filter { it.id !in NotificationChannel.SYSTEM_RESERVED_IDS }
}

private enum class TextRule(val title: Int, val hint: Int) {
    PEOPLE(R.string.essential_rule_people, R.string.essential_rule_people_hint),
    KEYWORDS(R.string.essential_rule_keywords, R.string.essential_rule_keywords_hint),
    EXCLUDED(R.string.essential_rule_excluded, R.string.essential_rule_excluded_hint),
}

@Composable
internal fun EssentialRulesSection(context: Context, allApps: List<AppItem>) {
    var rules by remember { mutableStateOf(readRules(context)) }
    var editing by remember { mutableStateOf<TextRule?>(null) }
    var showChannelDialog by remember { mutableStateOf(false) }

    fun update(newRules: RulesState) {
        rules = newRules
        writeRules(context, newRules)
    }

    fun values(rule: TextRule): List<String> = when (rule) {
        TextRule.PEOPLE -> rules.people
        TextRule.KEYWORDS -> rules.keywords
        TextRule.EXCLUDED -> rules.excludedKeywords
    }

    fun setValues(rule: TextRule, values: List<String>) = update(
        when (rule) {
            TextRule.PEOPLE -> rules.copy(people = values)
            TextRule.KEYWORDS -> rules.copy(keywords = values)
            TextRule.EXCLUDED -> rules.copy(excludedKeywords = values)
        }
    )

    editing?.let { rule ->
        AddTextDialog(
            rule = rule,
            onDismiss = { editing = null },
            onAdd = { value ->
                if (values(rule).none { it.equals(value, ignoreCase = true) }) {
                    setValues(rule, values(rule) + value)
                }
                editing = null
            },
        )
    }

    if (showChannelDialog) {
        ChannelDialog(
            context = context,
            allApps = allApps,
            selected = rules.channels,
            onChanged = { update(rules.copy(channels = it)) },
            onDismiss = { showChannelDialog = false },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.essential_rules_title),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp),
        )
        TextRule.entries.forEach { rule ->
            RuleCard(
                title = stringResource(rule.title),
                summary = stringResource(rule.hint),
                labels = values(rule),
                onAdd = { editing = rule },
                onRemove = { index ->
                    setValues(rule, values(rule).filterIndexed { i, _ -> i != index })
                },
            )
        }
        RuleCard(
            title = stringResource(R.string.essential_rule_channels),
            summary = stringResource(R.string.essential_rule_channels_hint),
            labels = rules.channels.map { it.label },
            onAdd = { showChannelDialog = true },
            onRemove = { index ->
                update(rules.copy(channels = rules.channels.filterIndexed { i, _ -> i != index }))
            },
        )
        SwitchCard(
            title = stringResource(R.string.essential_rule_priority),
            summary = stringResource(R.string.essential_rule_priority_hint),
            checked = rules.priorityConversations,
            onCheckedChange = { update(rules.copy(priorityConversations = it)) },
        )
        SwitchCard(
            title = stringResource(R.string.essential_rule_skip_organized),
            summary = stringResource(R.string.essential_rule_skip_organized_hint),
            checked = rules.skipOrganized,
            onCheckedChange = { update(rules.copy(skipOrganized = it)) },
        )
    }
}

@Composable
private fun RuleSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = modifier.fillMaxWidth().padding(16.dp)) { content() }
    }
}

@Composable
private fun RuleText(title: String, summary: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RuleCard(
    title: String,
    summary: String,
    labels: List<String>,
    onAdd: () -> Unit,
    onRemove: (Int) -> Unit,
    leadingIcon: (@Composable (Int) -> Unit)? = null,
) {
    RuleSurface {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RuleText(title, summary, Modifier.weight(1f))
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = onAdd) {
                Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.add))
            }
        }
        if (labels.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                labels.forEachIndexed { index, label ->
                    InputChip(
                        selected = false,
                        onClick = { onRemove(index) },
                        label = {
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        leadingIcon = leadingIcon?.let { icon -> { icon(index) } },
                        trailingIcon = {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.remove),
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun SwitchCard(
    title: String,
    summary: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    RuleSurface(
        modifier = Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RuleText(title, summary, Modifier.weight(1f))
            Spacer(modifier = Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
    }
}

@Composable
private fun AddTextDialog(rule: TextRule, onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var value by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(rule.title)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                supportingText = { Text(stringResource(rule.hint)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onAdd(value.trim()) }, enabled = value.isNotBlank()) {
                Text(stringResource(R.string.add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun ChannelDialog(
    context: Context,
    allApps: List<AppItem>,
    selected: List<ChannelRule>,
    onChanged: (List<ChannelRule>) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var app by remember { mutableStateOf<AppItem?>(null) }
    var channels by remember { mutableStateOf<List<NotificationChannel>?>(null) }

    LaunchedEffect(app) {
        channels = app?.let {
            withContext(Dispatchers.IO) { loadChannels(context, it.packageName) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app?.label ?: stringResource(R.string.essential_rule_channels)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().height(420.dp)) {
                val currentApp = app
                if (currentApp == null) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.search_apps)) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val filtered = remember(allApps, query) {
                        allApps.filter {
                            if (query.isBlank()) !it.isSystem
                            else it.label.contains(query, ignoreCase = true) ||
                                it.packageName.contains(query, ignoreCase = true)
                        }
                    }
                    LazyColumn {
                        items(filtered, key = { it.packageName }) { item ->
                            Text(
                                text = item.label,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { app = item }
                                    .padding(12.dp),
                            )
                        }
                    }
                } else if (channels?.isEmpty() == true) {
                    Text(stringResource(R.string.essential_no_channels))
                } else {
                    LazyColumn {
                        items(channels.orEmpty(), key = { it.id }) { channel ->
                            val channelName = channel.name?.toString() ?: channel.id
                            val isSelected = selected.any {
                                it.pkg == currentApp.packageName && it.id == channel.id
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .toggleable(value = isSelected, role = Role.Checkbox) { on ->
                                        val others = selected.filterNot {
                                            it.pkg == currentApp.packageName && it.id == channel.id
                                        }
                                        onChanged(
                                            if (on) {
                                                others + ChannelRule(
                                                    pkg = currentApp.packageName,
                                                    id = channel.id,
                                                    label = "${currentApp.label}: $channelName",
                                                )
                                            } else {
                                                others
                                            }
                                        )
                                    }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = isSelected, onCheckedChange = null)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(channelName)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.essential_rule_done)) }
        },
        dismissButton = {
            if (app != null) {
                TextButton(onClick = { app = null }) {
                    Text(stringResource(R.string.essential_rule_back))
                }
            }
        },
    )
}
