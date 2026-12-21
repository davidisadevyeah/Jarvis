package com.example.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

/**
 * Reprezintă un contact exact așa cum este salvat în telefon.
 * Nu îmbinăm NICIODATĂ contactele duplicate și păstrăm intacte emoji-urile și diacriticele românești.
 */
data class DeviceContactEntry(
    val dataId: Long,
    val contactId: Long,
    val displayName: String,
    val phoneNumber: String,
    val typeLabel: String
)

object ContactsHelper {

    fun hasContactsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Citește toate intrările telefonice distincte fără a modifica agenda
     * și fără a elimina sau îmbina duplicatele.
     */
    fun loadAllContacts(context: Context): List<DeviceContactEntry> {
        if (!hasContactsPermission(context)) return emptyList()

        val results = mutableListOf<DeviceContactEntry>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL
        )

        val cursor = try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE UNICODE ASC"
            )
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }

        cursor?.use { c ->
            val idIdx = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone._ID)
            val contactIdIdx = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIdx = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val numIdx = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val typeIdx = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)
            val labelIdx = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LABEL)

            while (c.moveToNext()) {
                val dataId = c.getLong(idIdx)
                val contactId = c.getLong(contactIdIdx)
                val rawName = c.getString(nameIdx) ?: "Fără nume"
                val rawNumber = c.getString(numIdx) ?: continue
                val type = c.getInt(typeIdx)
                val customLabel = c.getString(labelIdx)
                val typeLabel = when (type) {
                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> "Mobil"
                    ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "Acasă"
                    ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> "Serviciu"
                    ContactsContract.CommonDataKinds.Phone.TYPE_MAIN -> "Principal"
                    ContactsContract.CommonDataKinds.Phone.TYPE_CUSTOM -> customLabel ?: "Personalizat"
                    else -> "Altul"
                }
                // Păstrăm numele EXACT (cu emoji-uri și diacritice) și fiecare înregistrare separat!
                results.add(
                    DeviceContactEntry(
                        dataId = dataId,
                        contactId = contactId,
                        displayName = rawName,
                        phoneNumber = rawNumber,
                        typeLabel = typeLabel
                    )
                )
            }
        }
        return results
    }

    /**
     * Caută contacte după numele original (păstrând emoji-uri & diacritice)
     * și după varianta fără diacritice (ex. „Ionut” găsește „Ionuț ❤️”).
     */
    fun searchContacts(context: Context, query: String): List<DeviceContactEntry> {
        val all = loadAllContacts(context)
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return all

        val normalizedQuery = RomanianTextUtils.normalizeForSearch(trimmed)
        val digitsQuery = trimmed.filter { it.isDigit() }

        return all.filter { entry ->
            val rawMatch = entry.displayName.contains(trimmed, ignoreCase = true)
            val normMatch = RomanianTextUtils.normalizeForSearch(entry.displayName)
                .contains(normalizedQuery, ignoreCase = false)
            val phoneMatch = digitsQuery.length >= 3 &&
                entry.phoneNumber.filter { it.isDigit() }.contains(digitsQuery)
            rawMatch || normMatch || phoneMatch
        }
    }
}
