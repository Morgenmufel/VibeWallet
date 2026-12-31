package com.vibewallet.operations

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
