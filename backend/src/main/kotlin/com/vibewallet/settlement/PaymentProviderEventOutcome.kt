package com.vibewallet.settlement

/** Outcomes reported by external payment provider adapters. */
enum class PaymentProviderEventOutcome {
    PENDING,
    SUCCEEDED,
    FAILED,
    UNKNOWN,
}
