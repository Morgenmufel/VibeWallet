package com.vibewallet.bankstub

/** Transfer categories tracked inside the isolated bank stub ledger. */
enum class SimulatedBankTransferKind {
    DEPOSIT,
    PAYOUT,
    RETURN,
}
