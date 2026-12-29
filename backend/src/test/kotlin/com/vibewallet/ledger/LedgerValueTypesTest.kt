package com.vibewallet.ledger

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.util.UUID

class LedgerValueTypesTest {
    @ParameterizedTest
    @ValueSource(strings = ["USD", "EUR", "JPY", "KWD"])
    fun `accepts valid uppercase ISO currency codes`(code: String) {
        assertThat(CurrencyCode(code).value).isEqualTo(code)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "US", "USDD", "rub", "123", "   ", "RU1"])
    fun `rejects invalid currency codes`(code: String) {
        assertThatThrownBy { CurrencyCode(code) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `rejects non-positive posting amount`() {
        assertThatThrownBy {
            JournalPostingLine(
                ledgerAccountId = UUID.randomUUID(),
                currencyCode = CurrencyCode("RUB"),
                postingDirection = PostingDirection.DEBIT,
                postingAmountMinor = 0L,
            )
        }.isInstanceOf(IllegalArgumentException::class.java)
    }
}
