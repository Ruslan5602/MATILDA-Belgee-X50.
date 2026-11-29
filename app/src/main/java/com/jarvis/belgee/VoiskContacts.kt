package com.jarvis.belgee

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import java.util.Locale

/** Contact book bridge recovered from VOISK 2.1.9: Android phonebook + ECARX PBAP refresh. */
class VoiskContacts(private val context: Context) {
    data class Contact(
        val id: String,
        val name: String,
        val phone: String,
        val phoneType: String,
        val tag: String
    )

    sealed class Lookup {
        data class One(val contact: Contact) : Lookup()
        data class Several(val contacts: List<Contact>) : Lookup()
        data object None : Lookup()
    }

    private val prefs = context.getSharedPreferences("matilda_contact_tags", Context.MODE_PRIVATE)

    fun hasPermission(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED

    /** Exact PBAP trigger found in VOISK 2.1.9: HICAR_STOPED to com.ecarx.btphone. */
    fun requestBluetoothPhonebookRefresh(): Boolean {
        val intent = Intent("android.intent.action.HICAR_STOPED").setPackage("com.ecarx.btphone")
        if (context.packageManager.getPackageInfoOrNull("com.ecarx.btphone") == null) return false
        context.sendBroadcast(intent)
        return true
    }

    fun readContacts(): List<Contact> {
        check(hasPermission()) { "Нет разрешения на чтение контактов" }
        val result = LinkedHashMap<String, Contact>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE
        )
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection, "${ContactsContract.CommonDataKinds.Phone.NUMBER} IS NOT NULL", null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val phoneCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val typeCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)
            while (cursor.moveToNext()) {
                val id = cursor.getString(idCol) ?: continue
                val name = cursor.getString(nameCol)?.trim().orEmpty().ifBlank { "Без имени" }
                val phone = cursor.getString(phoneCol)?.trim().orEmpty()
                if (phone.isBlank()) continue
                val key = "$id|${normalizePhone(phone)}"
                val tag = prefs.getString("tag_${normalizePhone(phone)}", "").orEmpty()
                val type = when (cursor.getInt(typeCol)) {
                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> "мобильный"
                    ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "домашний"
                    ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> "рабочий"
                    else -> "другой"
                }
                result[key] = Contact(id, name, phone, type, tag)
            }
        }
        return result.values.toList()
    }

    fun saveTag(phone: String, tag: String) {
        val key = normalizePhone(phone)
        require(key.isNotBlank()) { "Некорректный номер телефона" }
        val clean = tag.trim().take(24)
        if (clean.isBlank()) prefs.edit().remove("tag_$key").apply()
        else prefs.edit().putString("tag_$key", clean).apply()
    }

    fun clearTags() {
        prefs.edit().clear().apply()
    }

    fun find(query: String, contacts: List<Contact> = readContacts()): Lookup {
        val q = normalizeText(query)
        if (q.isBlank()) return Lookup.None
        val digits = normalizePhone(query)
        val matches = contacts.filter { c ->
            val name = normalizeText(c.name)
            val tag = normalizeText(c.tag)
            name.contains(q) || (tag.isNotBlank() && tag.contains(q)) ||
                (digits.length >= 4 && normalizePhone(c.phone).contains(digits))
        }.distinctBy { normalizePhone(it.phone) }
        return when (matches.size) {
            0 -> Lookup.None
            1 -> Lookup.One(matches.first())
            else -> Lookup.Several(matches.take(8))
        }
    }

    fun dial(contact: Contact) {
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", contact.phone, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun normalizeText(value: String): String = value.lowercase(Locale.ROOT)
        .replace('ё', 'е').replace(Regex("[^\\p{L}\\p{N}+ ]"), " ")
        .replace(Regex("\\s+"), " ").trim()

    private fun normalizePhone(value: String): String = value.filter { it.isDigit() || it == '+' }
}

private fun android.content.pm.PackageManager.getPackageInfoOrNull(packageName: String) =
    try {
        @Suppress("DEPRECATION")
        getPackageInfo(packageName, 0)
    } catch (_: Exception) { null }
