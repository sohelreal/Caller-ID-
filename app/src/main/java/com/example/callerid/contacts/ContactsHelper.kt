package com.example.callerid.contacts

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import com.example.callerid.location.PhoneLocationResolver
import com.example.callerid.network.CallerApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SavedContactItem(
    val id: String,
    val name: String,
    val rawNumber: String,
    val e164Number: String,
    val locationText: String,
    val carrierText: String
)

object ContactsHelper {

    suspend fun loadContacts(
        context: Context,
        defaultRegion: String = "CA"
    ): List<SavedContactItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<SavedContactItem>()
        val seenNumbers = mutableSetOf<String>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)

            while (cursor.moveToNext()) {
                val id = cursor.getString(idIdx).orEmpty()
                val rawName = cursor.getString(nameIdx)?.trim().orEmpty()
                val rawNumber = cursor.getString(numIdx)?.trim().orEmpty()

                if (rawNumber.isEmpty()) continue

                val e164 = CallerApiClient.normalizeToE164(rawNumber, defaultRegion)
                if (!seenNumbers.add(e164)) continue

                val geo = PhoneLocationResolver.resolveLocation(e164, defaultRegion)
                results.add(
                    SavedContactItem(
                        id = id,
                        name = rawName.ifEmpty { e164 },
                        rawNumber = rawNumber,
                        e164Number = e164,
                        locationText = geo.regionDescription,
                        carrierText = geo.carrierName
                    )
                )
            }
        }

        results
    }

    suspend fun findContactByNumber(
        context: Context,
        rawNumber: String,
        defaultRegion: String = "CA"
    ): SavedContactItem? = withContext(Dispatchers.IO) {
        val trimmedRaw = rawNumber.trim()
        if (trimmedRaw.isEmpty()) return@withContext null

        val e164 = CallerApiClient.normalizeToE164(trimmedRaw, defaultRegion)
        val candidates = listOf(e164, trimmedRaw).distinct()

        for (candidate in candidates) {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(candidate)
            )
            val projection = arrayOf(
                ContactsContract.PhoneLookup._ID,
                ContactsContract.PhoneLookup.DISPLAY_NAME,
                ContactsContract.PhoneLookup.NUMBER
            )

            context.contentResolver.query(lookupUri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.PhoneLookup._ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.PhoneLookup.NUMBER)

                    val id = cursor.getString(idIdx).orEmpty()
                    val name = cursor.getString(nameIdx)?.trim().orEmpty()
                    val matchedNumber = cursor.getString(numIdx)?.trim().orEmpty().ifEmpty { candidate }
                    val geo = PhoneLocationResolver.resolveLocation(e164, defaultRegion)

                    return@withContext SavedContactItem(
                        id = id,
                        name = name.ifEmpty { e164 },
                        rawNumber = matchedNumber,
                        e164Number = e164,
                        locationText = geo.regionDescription,
                        carrierText = geo.carrierName
                    )
                }
            }
        }

        null
    }
}
