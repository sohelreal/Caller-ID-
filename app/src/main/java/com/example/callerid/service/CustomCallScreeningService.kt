package com.example.callerid.service

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import com.example.callerid.cache.CallerLookupRepository
import com.example.callerid.overlay.CallerOverlayManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CustomCallScreeningService : CallScreeningService() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onScreenCall(callDetails: Call.Details) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            callDetails.callDirection != Call.Details.DIRECTION_INCOMING
        ) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }

        val phoneNumber = callDetails.handle?.schemeSpecificPart.orEmpty()
        val repo = CallerLookupRepository(applicationContext)

        serviceScope.launch {
            if (repo.isNumberBlocked(phoneNumber)) {
                val blockBuilder = CallResponse.Builder()
                    .setDisallowCall(true)
                    .setRejectCall(true)
                    .setSkipNotification(true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    blockBuilder.setSkipCallLog(false)
                }
                respondToCall(callDetails, blockBuilder.build())
                return@launch
            }

            val profile = repo.resolveCaller(phoneNumber)

            val responseBuilder = CallResponse.Builder()
            if (profile.isSpam) {
                responseBuilder
                    .setDisallowCall(true)
                    .setRejectCall(true)
                    .setSkipNotification(true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    responseBuilder.setSkipCallLog(false)
                }
            } else {
                responseBuilder
                    .setDisallowCall(false)
                    .setRejectCall(false)
            }

            respondToCall(callDetails, responseBuilder.build())

            if (!profile.isSpam) {
                val subtitle = listOfNotNull(
                    profile.e164Number,
                    profile.locationText.takeIf { it.isNotBlank() },
                    profile.carrierText.takeIf { it.isNotBlank() && it != "Unknown Carrier" }
                ).joinToString(" • ")

                withContext(Dispatchers.Main) {
                    CallerOverlayManager.showOverlay(
                        context = applicationContext,
                        number = subtitle,
                        name = profile.name,
                        category = profile.category
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
