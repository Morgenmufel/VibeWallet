package com.vibewallet.settlement

/** Supported country entry for licensee settlement operations. */
data class SupportedCountry(
    val code: String,
    val name: String,
    val defaultCurrencyCode: String,
    val enabled: Boolean,
)

/** Read-only catalog of supported settlement countries stored in the database. */
interface SupportedCountryCatalog {
    fun findEnabledCountries(): List<SupportedCountry>
}
