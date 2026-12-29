package com.vibewallet.operations

/** Categories of monetary operations orchestrated by the core workflow engine. */
enum class MonetaryOperationType {
    TRANSFER,
    FX,
    DEPOSIT,
    PAYOUT,
    BANK_RETURN,
}

/** Persistent workflow states of a monetary operation. */
enum class MonetaryOperationState {
    ACCEPTED,
    PENDING_APPROVAL,
    READY,
    PAUSED,
    DISPATCHING,
    AWAITING_PROVIDER,
    INVESTIGATION,
    SUCCEEDED,
    FAILED,
    CANCELLED,
}
