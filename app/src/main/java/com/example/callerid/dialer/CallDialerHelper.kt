package com.example.callerid.dialer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.core.content.ContextCompat

object CallDialerHelper {

    fun placeCall(context: Context, rawNumber: String) {
        val cleaned = rawNumber.trim()
        if (cleaned.isEmpty()) {
            Toast.makeText(context, "Enter a phone number first", Toast.LENGTH_SHORT).show()
            return
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(context, "CALL_PHONE permission is required", Toast.LENGTH_SHORT).show()
            return
        }

        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        val uri = Uri.fromParts("tel", cleaned, null)
        try {
            telecomManager.placeCall(uri, Bundle())
        } catch (_: SecurityException) {
            Toast.makeText(context, "Set app as default dialer or grant call permission", Toast.LENGTH_SHORT).show()
        }
    }
}
