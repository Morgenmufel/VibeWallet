package com.vibewallet.settlement

/** Supported payout routing modes inside the configured country. */
enum class PayoutRouteType {
    SAME_BANK,
    DOMESTIC_INTERBANK,
}

/** Outcomes reported by external payment provider adapters. */
enum class ProviderEventOutcome {
    PENDING,
    SUCCEEDED,
    FAILED,
    UNKNOWN,
}
