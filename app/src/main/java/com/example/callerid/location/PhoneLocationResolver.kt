package com.example.callerid.location

import com.google.i18n.phonenumbers.PhoneNumberToCarrierMapper
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.geocoding.PhoneNumberOfflineGeocoder
import java.util.Locale

data class NumberLocationInfo(
    val e164Number: String,
    val regionDescription: String,
    val carrierName: String,
    val countryIso: String?
)

object PhoneLocationResolver {

    private val phoneUtil = PhoneNumberUtil.getInstance()
    private val geocoder = PhoneNumberOfflineGeocoder.getInstance()
    private val carrierMapper = PhoneNumberToCarrierMapper.getInstance()

    fun resolveLocation(
        rawNumber: String,
        defaultRegion: String = "CA",
        locale: Locale = Locale.getDefault()
    ): NumberLocationInfo {
        return try {
            val parsed = phoneUtil.parse(rawNumber, defaultRegion)
            val e164 = phoneUtil.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164)

            val region = geocoder.getDescriptionForNumber(parsed, locale)
                .ifBlank { phoneUtil.getRegionCodeForNumber(parsed) ?: "Unknown Region" }

            val carrier = carrierMapper.getNameForNumber(parsed, locale)
                .ifBlank { "Unknown Carrier" }

            val iso = phoneUtil.getRegionCodeForNumber(parsed)

            NumberLocationInfo(
                e164Number = e164,
                regionDescription = region,
                carrierName = carrier,
                countryIso = iso
            )
        } catch (e: Exception) {
            NumberLocationInfo(
                e164Number = rawNumber,
                regionDescription = "Unknown Location",
                carrierName = "Unknown Carrier",
                countryIso = null
            )
        }
    }
}
