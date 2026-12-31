package com.vibewallet.ledger

/** Accounting stage recorded on a journal transaction. */
enum class JournalTransactionStage {
    RESERVE,
    RELEASE,
    CAPTURE,
    POST,
    RETURN,
}
