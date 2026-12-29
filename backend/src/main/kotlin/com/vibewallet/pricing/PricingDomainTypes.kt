package com.vibewallet.pricing

/** Operation categories that support configurable basis-point fee rates. */
enum class FeeOperationType {
    PAYOUT,
    CROSS_OWNER_TRANSFER,
}

/** Operation categories that issue temporary execution quotes. */
enum class QuoteOperationType {
    TRANSFER,
    PAYOUT,
    FX,
}
