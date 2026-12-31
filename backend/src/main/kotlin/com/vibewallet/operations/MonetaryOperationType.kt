package com.vibewallet.operations

/** Categories of monetary operations orchestrated by the core workflow engine. */
enum class MonetaryOperationType {
    TRANSFER,
    FX,
    DEPOSIT,
    PAYOUT,
    BANK_RETURN,
}
