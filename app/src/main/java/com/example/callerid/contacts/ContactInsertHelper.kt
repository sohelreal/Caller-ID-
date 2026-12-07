package com.example.callerid.contacts

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast

object ContactInsertHelper {

    fun launchAddContact(
        context: Context,
        phoneNumber: String,
        suggestedName: String? = null,
        phoneType: Int = ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
    ) {
        val cleanedNumber = phoneNumber.trim()
        if (cleanedNumber.isEmpty()) {
            Toast.makeText(context, "No phone number to save", Toast.LENGTH_SHORT).show()
            return
        }

        val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.PHONE, cleanedNumber)
            putExtra(ContactsContract.Intents.Insert.PHONE_TYPE, phoneType)

            val cleanName = suggestedName
                ?.trim()
                ?.takeIf {
                    it.isNotEmpty() &&
                        !it.equals("Unknown Caller", ignoreCase = true) &&
                        !it.equals("Suspected Spam", ignoreCase = true)
                }

            if (cleanName != null) {
                putExtra(ContactsContract.Intents.Insert.NAME, cleanName)
            }

            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No Contacts app found on device", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchEditOrAddContact(
        context: Context,
        phoneNumber: String,
        suggestedName: String? = null,
        existingContactLookupUri: Uri? = null
    ) {
        if (existingContactLookupUri != null) {
            val editIntent = Intent(Intent.ACTION_EDIT).apply {
                setDataAndType(existingContactLookupUri, ContactsContract.Contacts.CONTENT_ITEM_TYPE)
                putExtra("finishActivityOnSaveCompleted", true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(editIntent)
                return
            } catch (_: ActivityNotFoundException) {
                // Fall through to insert intent
            }
        }
        launchAddContact(
            context = context,
            phoneNumber = phoneNumber,
            suggestedName = suggestedName
        )
    }
}
