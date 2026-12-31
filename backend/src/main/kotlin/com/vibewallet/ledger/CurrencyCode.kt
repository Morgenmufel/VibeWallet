package com.vibewallet.ledger

private val ISO_CURRENCY_CODE_REGEX = Regex("^[A-Z]{3}$")

/** Three-letter uppercase ISO currency code matching the SQL constraint `^[A-Z]{3}$`. */
@JvmInline
value class CurrencyCode(
    val value: String,
) {
    init {
        require(ISO_CURRENCY_CODE_REGEX.matches(value)) {
            "Currency code must match ^[A-Z]{3}$: '$value'"
        }
    }
}
