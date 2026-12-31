package com.vibewallet.kyc

/** Lifecycle states of a KYC verification application. */
enum class KycApplicationStatus {
    DRAFT,
    SUBMITTED,
    CHECKING,
    REVIEW,
    APPROVED,
    REJECTED,
}
