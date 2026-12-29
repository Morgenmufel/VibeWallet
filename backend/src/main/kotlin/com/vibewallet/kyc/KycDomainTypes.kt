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

/** Captured artifact types accepted during a KYC camera session. */
enum class KycArtifactKind {
    DOCUMENT_FRONT,
    DOCUMENT_REGISTRATION,
    SELFIE_WITH_DOCUMENT,
    LIVENESS_EVIDENCE,
}
