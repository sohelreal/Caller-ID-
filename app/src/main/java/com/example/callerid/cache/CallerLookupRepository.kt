package com.example.callerid.cache

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.callerid.contacts.ContactsHelper
import com.example.callerid.location.PhoneLocationResolver
import com.example.callerid.network.CallerApiClient
import com.example.callerid.network.SpamReportRequest
import kotlinx.coroutines.withTimeoutOrNull

data class ResolvedCallerProfile(
    val e164Number: String,
    val name: String,
    val category: String,
    val locationText: String,
    val carrierText: String,
    val isSpam: Boolean,
    val spamScore: Int
)

class CallerLookupRepository(private val context: Context) {

    private val db = AppDatabase.getInstance(context)
    private val dao = db.callerCacheDao()
    private val blockedDao = db.blockedNumberDao()
    private val ttlMillis = 24 * 60 * 60 * 1000L // 24 hours

    suspend fun resolveCaller(
        rawNumber: String,
        defaultRegion: String = "CA"
    ): ResolvedCallerProfile {
        val localGeo = PhoneLocationResolver.resolveLocation(rawNumber, defaultRegion)
        val e164 = localGeo.e164Number
        val now = System.currentTimeMillis()

        // 0. Check saved device contacts first (if READ_CONTACTS is granted)
        val hasContactsPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (hasContactsPerm) {
            val savedContact = ContactsHelper.findContactByNumber(context, e164, defaultRegion)
            if (savedContact != null) {
                return ResolvedCallerProfile(
                    e164Number = e164,
                    name = savedContact.name,
                    category = "Saved Contact",
                    locationText = savedContact.locationText,
                    carrierText = savedContact.carrierText,
                    isSpam = false,
                    spamScore = 0
                )
            }
        }

        // 1. Check fresh local Room cache
        val cached = dao.getByNumber(e164)
        if (cached != null && (now - cached.cachedAtMillis) < ttlMillis) {
            return ResolvedCallerProfile(
                e164Number = cached.e164Number,
                name = cached.callerName,
                category = cached.category,
                locationText = cached.locationLabel,
                carrierText = cached.carrierName,
                isSpam = cached.isSpam,
                spamScore = cached.spamScore
            )
        }

        // 2. Query backend API with a strict timeout (< 5s CallScreeningService limit)
        val apiResult = withTimeoutOrNull(3200L) {
            try {
                CallerApiClient.api.lookupNumber(e164)
            } catch (_: Exception) {
                null
            }
        }

        val resolvedName = apiResult?.name?.takeIf { it.isNotBlank() } ?: "Unknown Caller"
        val resolvedCategory = apiResult?.category?.takeIf { it.isNotBlank() } ?: "Unverified"
        val resolvedLocation = apiResult?.locationLabel?.takeIf { it.isNotBlank() }
            ?: localGeo.regionDescription
        val resolvedIsSpam = apiResult?.isSpam ?: false
        val resolvedSpamScore = apiResult?.spamScore ?: 0

        // 3. Save to Room cache
        dao.upsert(
            CallerCacheEntity(
                e164Number = e164,
                callerName = resolvedName,
                category = resolvedCategory,
                locationLabel = resolvedLocation,
                carrierName = localGeo.carrierName,
                isSpam = resolvedIsSpam,
                spamScore = resolvedSpamScore,
                cachedAtMillis = now
            )
        )

        return ResolvedCallerProfile(
            e164Number = e164,
            name = resolvedName,
            category = resolvedCategory,
            locationText = resolvedLocation,
            carrierText = localGeo.carrierName,
            isSpam = resolvedIsSpam,
            spamScore = resolvedSpamScore
        )
    }

    suspend fun syncSavedContactsToCache(
        context: Context,
        defaultRegion: String = "CA"
    ) {
        val hasContactsPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasContactsPerm) return

        val savedContacts = ContactsHelper.loadContacts(context, defaultRegion)
        val now = System.currentTimeMillis()

        savedContacts.forEach { contact ->
            dao.upsert(
                CallerCacheEntity(
                    e164Number = contact.e164Number,
                    callerName = contact.name,
                    category = "Saved Contact",
                    locationLabel = contact.locationText,
                    carrierName = contact.carrierText,
                    isSpam = false,
                    spamScore = 0,
                    cachedAtMillis = now
                )
            )
        }
    }

    suspend fun reportSpamNumber(
        rawNumber: String,
        locationLabel: String?,
        deviceHash: String,
        defaultRegion: String = "CA"
    ): Boolean {
        val e164 = CallerApiClient.normalizeToE164(rawNumber, defaultRegion)
        return try {
            val resp = CallerApiClient.api.reportSpam(
                SpamReportRequest(
                    e164Number = e164,
                    locationLabel = locationLabel,
                    deviceHash = deviceHash
                )
            )
            if (resp.success) {
                val existing = dao.getByNumber(e164)
                dao.upsert(
                    CallerCacheEntity(
                        e164Number = e164,
                        callerName = existing?.callerName ?: "Suspected Spam",
                        category = "Spam",
                        locationLabel = existing?.locationLabel ?: (locationLabel ?: "Unknown Location"),
                        carrierName = existing?.carrierName ?: "Unknown Carrier",
                        isSpam = true,
                        spamScore = (existing?.spamScore ?: 0) + 1,
                        cachedAtMillis = System.currentTimeMillis()
                    )
                )
            }
            resp.success
        } catch (_: Exception) {
            false
        }
    }

    suspend fun isNumberBlocked(rawNumber: String, defaultRegion: String = "CA"): Boolean {
        val e164 = CallerApiClient.normalizeToE164(rawNumber, defaultRegion)
        return blockedDao.isBlocked(e164)
    }

    suspend fun blockNumber(
        rawNumber: String,
        displayName: String,
        reason: String = "Blocked by user",
        defaultRegion: String = "CA"
    ) {
        val e164 = CallerApiClient.normalizeToE164(rawNumber, defaultRegion)
        blockedDao.block(
            BlockedNumberEntity(
                e164Number = e164,
                displayName = displayName.ifBlank { e164 },
                reason = reason
            )
        )
    }

    suspend fun unblockNumber(rawNumber: String, defaultRegion: String = "CA") {
        val e164 = CallerApiClient.normalizeToE164(rawNumber, defaultRegion)
        blockedDao.unblock(e164)
    }

    fun observeBlockedNumbers() = blockedDao.observeAllBlocked()
}
