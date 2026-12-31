package com.vibewallet.settlement

/** Read-only catalog of supported settlement countries stored in the database. */
interface SupportedCountryCatalog {
    fun findEnabledCountries(): List<SupportedCountry>
}
