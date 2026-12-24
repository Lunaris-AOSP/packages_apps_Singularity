/*
 * SPDX-FileCopyrightText: 2025-2026 AxionOS
 * SPDX-FileCopyrightText: 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.settings.fragments.notifications

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.Settings
import android.util.Log
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.settings.R
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val TAG = "EssentialContacts"
private const val ESSENTIAL_CONTACTS_KEY = Settings.Secure.ESSENTIAL_CONTACT_LIST
private const val INCLUDE_GROUPS_KEY = "essential_contacts_include_groups"

private const val MAX_SETTING_LENGTH = 32768

private const val SQL_IN_BATCH_SIZE = 500
private const val PHOTO_CACHE_SIZE = 100

private data class Contact(
    val lookupKey: String,
    val name: String,
    val phones: List<String>,
    val emails: List<String>,
    val photoUri: String? = null,
) {
    val label: String
        get() = name.ifEmpty { phones.firstOrNull() ?: emails.firstOrNull() ?: lookupKey }

    val detail: String?
        get() = phones.firstOrNull() ?: emails.firstOrNull()

    private val phoneDigits: List<String> by lazy(LazyThreadSafetyMode.NONE) {
        phones.map { phone -> phone.filter { it.isDigit() } }
    }

    fun matches(query: String, queryDigits: String): Boolean =
        name.contains(query, ignoreCase = true) ||
            emails.any { it.contains(query, ignoreCase = true) } ||
            (queryDigits.length >= 2 && phoneDigits.any { it.contains(queryDigits) })
}

private fun filterContacts(contacts: List<Contact>, query: String): List<Contact> {
    val text = query.trim()
    if (text.isEmpty()) return contacts
    val digits = if (text.any { it.isLetter() }) "" else text.filter { it.isDigit() }
    return contacts.filter { it.matches(text, digits) }
}

private class ContactSummary(val lookupKey: String, val name: String?, val photoUri: String?)

private val SUMMARY_PROJECTION =
    arrayOf(Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_THUMBNAIL_URI)

private fun Cursor.toSummary() = ContactSummary(getString(0), getString(1), getString(2))

private fun JSONArray?.toStringList(): List<String> =
    (0 until (this?.length() ?: 0)).map { this!!.getString(it) }

private fun readContacts(context: Context): List<Contact> {
    val json = Settings.Secure.getString(context.contentResolver, ESSENTIAL_CONTACTS_KEY)
    if (json.isNullOrBlank()) return emptyList()
    return try {
        val array = JSONArray(json)
        (0 until array.length()).map {
            val contact = array.getJSONObject(it)
            Contact(
                lookupKey = contact.optString("k"),
                name = contact.optString("n"),
                phones = contact.optJSONArray("p").toStringList(),
                emails = contact.optJSONArray("e").toStringList(),
            )
        }
    } catch (e: JSONException) {
        Log.e(TAG, "Invalid essential contacts", e)
        emptyList()
    }
}

private fun writeContacts(context: Context, contacts: List<Contact>): Boolean {
    val array = JSONArray()
    contacts.forEach {
        array.put(
            JSONObject()
                .put("k", it.lookupKey)
                .put("n", it.name)
                .put("p", JSONArray(it.phones))
                .put("e", JSONArray(it.emails))
        )
    }
    val json = array.toString()
    if (json.length > MAX_SETTING_LENGTH) return false
    return Settings.Secure.putString(context.contentResolver, ESSENTIAL_CONTACTS_KEY, json)
}

private fun loadSummaries(
    resolver: ContentResolver,
    lookupKeys: List<String>,
): Map<String, ContactSummary> {
    val summaries = mutableMapOf<String, ContactSummary>()
    lookupKeys.chunked(SQL_IN_BATCH_SIZE).forEach { batch ->
        resolver.query(
            Contacts.CONTENT_URI,
            SUMMARY_PROJECTION,
            "${Contacts.LOOKUP_KEY} IN (${batch.joinToString(",") { "?" }})",
            batch.toTypedArray(),
            null,
        )?.use {
            while (it.moveToNext()) {
                val summary = it.toSummary()
                summaries[summary.lookupKey] = summary
            }
        }
    }
    for (key in lookupKeys) {
        if (key.isEmpty() || key in summaries) continue
        val uri = Uri.withAppendedPath(Contacts.CONTENT_LOOKUP_URI, key)
        resolver.query(uri, SUMMARY_PROJECTION, null, null, null)?.use {
            if (it.moveToFirst()) summaries[key] = it.toSummary()
        }
    }
    return summaries
}

private fun loadValues(
    resolver: ContentResolver,
    uri: Uri,
    idColumn: String,
    column: String,
): Map<Long, Set<String>> {
    val values = mutableMapOf<Long, MutableSet<String>>()
    resolver.query(uri, arrayOf(idColumn, column), null, null, null)?.use {
        while (it.moveToNext()) {
            val value = it.getString(1)
            if (!value.isNullOrBlank()) {
                values.getOrPut(it.getLong(0)) { mutableSetOf() }.add(value.trim())
            }
        }
    }
    return values
}

private fun loadAllContacts(resolver: ContentResolver): List<Contact> {
    val phones = loadValues(resolver, Phone.CONTENT_URI, Phone.CONTACT_ID, Phone.NUMBER)
    val emails = loadValues(resolver, Email.CONTENT_URI, Email.CONTACT_ID, Email.ADDRESS)
    val contacts = mutableListOf<Contact>()
    resolver.query(
        Contacts.CONTENT_URI,
        arrayOf(
            Contacts._ID,
            Contacts.LOOKUP_KEY,
            Contacts.DISPLAY_NAME_PRIMARY,
            Contacts.PHOTO_THUMBNAIL_URI,
        ),
        null,
        null,
        null,
    )?.use {
        while (it.moveToNext()) {
            val id = it.getLong(0)
            val lookupKey = it.getString(1)
            if (lookupKey.isNullOrEmpty()) continue
            contacts.add(
                Contact(
                    lookupKey = lookupKey,
                    name = it.getString(2).orEmpty().trim(),
                    phones = phones[id].orEmpty().toList(),
                    emails = emails[id].orEmpty().toList(),
                    photoUri = it.getString(3),
                )
            )
        }
    }
    return contacts.distinctBy { it.lookupKey }
}

@Composable
internal fun EssentialContactsSection(context: Context) {
    var contacts by remember { mutableStateOf(readContacts(context)) }
    var summaries by remember { mutableStateOf<Map<String, ContactSummary>>(emptyMap()) }
    var includeGroups by remember {
        mutableStateOf(
            Settings.Secure.getInt(context.contentResolver, INCLUDE_GROUPS_KEY, 0) == 1
        )
    }
    var showPicker by remember { mutableStateOf(false) }
    val photoCache = remember { LruCache<String, ImageBitmap>(PHOTO_CACHE_SIZE) }

    LaunchedEffect(contacts) {
        summaries = withContext(Dispatchers.IO) {
            loadSummaries(context.contentResolver, contacts.map { it.lookupKey })
        }
    }

    fun update(newContacts: List<Contact>): Boolean {
        if (!writeContacts(context, newContacts)) return false
        contacts = newContacts
        return true
    }

    if (showPicker) {
        ContactDialog(
            context = context,
            photoCache = photoCache,
            saved = contacts,
            onDismiss = { showPicker = false },
            onDone = {
                if (update(it)) {
                    showPicker = false
                } else {
                    Toast.makeText(context, R.string.essential_contacts_too_many, Toast.LENGTH_LONG)
                        .show()
                }
            },
        )
    }

    val shownContacts = contacts
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RuleCard(
            title = stringResource(R.string.essential_contacts),
            summary = stringResource(R.string.essential_contacts_description),
            labels = shownContacts.map {
                summaries[it.lookupKey]?.name?.takeIf { name -> name.isNotBlank() } ?: it.label
            },
            onAdd = { showPicker = true },
            onRemove = { index -> update(shownContacts.filterIndexed { i, _ -> i != index }) },
            leadingIcon = { index ->
                val photoUri = summaries[shownContacts[index].lookupKey]?.photoUri
                ContactPhoto(context, photoCache, photoUri, 20.dp)
            },
        )
        SwitchCard(
            title = stringResource(R.string.essential_contacts_include_groups),
            summary = stringResource(R.string.essential_contacts_include_groups_summary),
            checked = includeGroups,
            enabled = shownContacts.isNotEmpty(),
            onCheckedChange = {
                includeGroups = it
                Settings.Secure.putInt(
                    context.contentResolver, INCLUDE_GROUPS_KEY, if (it) 1 else 0)
            },
        )
    }
}

@Composable
private fun ContactPhoto(
    context: Context,
    photoCache: LruCache<String, ImageBitmap>,
    photoUri: String?,
    size: Dp,
) {
    var photo by remember(photoUri) {
        mutableStateOf<ImageBitmap?>(photoUri?.let { photoCache.get(it) })
    }
    LaunchedEffect(photoUri) {
        if (photoUri == null || photo != null) return@LaunchedEffect
        photo = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(Uri.parse(photoUri))?.use {
                    BitmapFactory.decodeStream(it)?.asImageBitmap()
                }?.also { photoCache.put(photoUri, it) }
            } catch (e: IOException) {
                null
            }
        }
    }

    val bitmap = photo
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(CircleShape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(size * 0.7f),
            )
        }
    }
}

@Composable
private fun ContactDialog(
    context: Context,
    photoCache: LruCache<String, ImageBitmap>,
    saved: List<Contact>,
    onDismiss: () -> Unit,
    onDone: (List<Contact>) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var allContacts by remember { mutableStateOf<List<Contact>?>(null) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(Unit) {
        val (loadedContacts, savedKeys) = withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val loaded = loadAllContacts(resolver)
            val loadedKeys = loaded.mapTo(mutableSetOf()) { it.lookupKey }
            val summaries = loadSummaries(resolver, saved.map { it.lookupKey })
            val current = saved
                .map { it.copy(lookupKey = summaries[it.lookupKey]?.lookupKey ?: it.lookupKey) }
                .distinctBy { it.lookupKey }
            val currentKeys = current.mapTo(mutableSetOf()) { it.lookupKey }
            val sorted = (loaded + current.filter { it.lookupKey !in loadedKeys }).sortedWith(
                compareByDescending<Contact> { it.lookupKey in currentKeys }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
            )
            sorted to currentKeys
        }
        selectedKeys = savedKeys
        allContacts = loadedContacts
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.essential_contacts_select)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().height(460.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.essential_contacts_search)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                )
                Spacer(modifier = Modifier.height(8.dp))
                val filtered = remember(allContacts, query) {
                    allContacts?.let { filterContacts(it, query) }
                }
                if (filtered.isNullOrEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (filtered == null) {
                            CircularProgressIndicator()
                        } else {
                            Text(stringResource(R.string.essential_contacts_not_found))
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(filtered, key = { it.lookupKey }) { contact ->
                            val isSelected = contact.lookupKey in selectedKeys
                            ContactRow(context, photoCache, contact, isSelected) { selected ->
                                selectedKeys =
                                    if (selected) selectedKeys + contact.lookupKey
                                    else selectedKeys - contact.lookupKey
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDone(allContacts.orEmpty().filter { it.lookupKey in selectedKeys })
                },
                enabled = allContacts != null,
            ) {
                Text(stringResource(R.string.essential_rule_done))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun ContactRow(
    context: Context,
    photoCache: LruCache<String, ImageBitmap>,
    contact: Contact,
    isSelected: Boolean,
    onSelectedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = isSelected,
                role = Role.Checkbox,
                onValueChange = onSelectedChange,
            )
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContactPhoto(context, photoCache, contact.photoUri, 36.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(contact.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            contact.detail?.takeIf { it != contact.label }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Checkbox(checked = isSelected, onCheckedChange = null)
    }
}
