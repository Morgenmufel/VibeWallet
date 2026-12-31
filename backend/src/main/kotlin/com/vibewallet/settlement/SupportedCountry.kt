package com.vibewallet.settlement

/** Supported country entry for licensee settlement operations. */
data class SupportedCountry(
    val code: String,
    val name: String,
    val defaultCurrencyCode: String,
    val enabled: Boolean,
)
