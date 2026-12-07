package com.example.callerid.cache

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "caller_cache")
data class CallerCacheEntity(
    @PrimaryKey val e164Number: String,
    val callerName: String,
    val category: String,
    val locationLabel: String,
    val carrierName: String,
    val isSpam: Boolean,
    val spamScore: Int,
    val cachedAtMillis: Long
)

@Entity(tableName = "blocked_numbers")
data class BlockedNumberEntity(
    @PrimaryKey val e164Number: String,
    val displayName: String,
    val reason: String = "Blocked by user",
    val blockedAtMillis: Long = System.currentTimeMillis()
)
