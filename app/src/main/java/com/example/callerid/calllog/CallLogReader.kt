package com.example.callerid.calllog

import android.content.Context
import android.provider.CallLog
import com.example.callerid.cache.CallerLookupRepository
import com.example.callerid.cache.ResolvedCallerProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

data class RecentCallItem(
    val id: String,
    val rawNumber: String,
    val callType: Int,
    val formattedTime: String,
    val durationSeconds: Long,
    val profile: ResolvedCallerProfile
)

object CallLogReader {

    suspend fun loadRecentCalls(
        context: Context,
        limit: Int = 30,
        defaultRegion: String = "CA"
    ): List<RecentCallItem> = withContext(Dispatchers.IO) {
        val repo = CallerLookupRepository(context)
        val rawEntries = mutableListOf<RawCallEntry>()

        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION
        )

        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            "${CallLog.Calls.DATE} DESC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
            val numIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
            val typeIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
            val dateIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
            val durIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)

            var count = 0
            while (cursor.moveToNext() && count < limit) {
                val number = cursor.getString(numIdx).orEmpty()
                if (number.isNotBlank()) {
                    rawEntries.add(
                        RawCallEntry(
                            id = cursor.getString(idIdx),
                            rawNumber = number,
                            callType = cursor.getInt(typeIdx),
                            timestampMillis = cursor.getLong(dateIdx),
                            durationSeconds = cursor.getLong(durIdx)
                        )
                    )
                    count++
                }
            }
        }

        val timeFormatter = DateFormat.getDateTimeInstance(
            DateFormat.SHORT,
            DateFormat.SHORT
        )

        rawEntries.map { entry ->
            async {
                val profile = repo.resolveCaller(entry.rawNumber, defaultRegion)
                RecentCallItem(
                    id = entry.id,
                    rawNumber = entry.rawNumber,
                    callType = entry.callType,
                    formattedTime = timeFormatter.format(Date(entry.timestampMillis)),
                    durationSeconds = entry.durationSeconds,
                    profile = profile
                )
            }
        }.awaitAll()
    }

    private data class RawCallEntry(
        val id: String,
        val rawNumber: String,
        val callType: Int,
        val timestampMillis: Long,
        val durationSeconds: Long
    )
}
