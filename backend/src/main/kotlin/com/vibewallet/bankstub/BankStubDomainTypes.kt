package com.vibewallet.bankstub

/** Transfer categories tracked inside the isolated bank stub ledger. */
enum class SimulatedTransferKind {
    DEPOSIT,
    PAYOUT,
    RETURN,
}

/** Outcomes simulated for external bank transfer requests. */
enum class SimulatedTransferOutcome {
    PENDING,
    SUCCEEDED,
    FAILED,
}
