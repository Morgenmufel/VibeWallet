package com.vibewallet.wallets.internal

import com.vibewallet.wallets.WalletCurrency
import com.vibewallet.wallets.WalletCurrencyCatalog
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import vibewallet.jooq.wallets.tables.references.WALLET_CURRENCY

@Repository
internal class JooqWalletCurrencyCatalog(
    private val dslContext: DSLContext,
) : WalletCurrencyCatalog {
    @Transactional(readOnly = true)
    override fun findAllEnabled(): List<WalletCurrency> =
        dslContext
            .select(
                WALLET_CURRENCY.CODE,
                WALLET_CURRENCY.NAME,
                WALLET_CURRENCY.MINOR_UNIT_SCALE,
                WALLET_CURRENCY.ENABLED,
            ).from(WALLET_CURRENCY)
            .where(WALLET_CURRENCY.ENABLED.isTrue)
            .orderBy(WALLET_CURRENCY.CODE.asc())
            .fetch { record ->
                WalletCurrency(
                    code = requireNotNull(record.get(WALLET_CURRENCY.CODE)),
                    name = requireNotNull(record.get(WALLET_CURRENCY.NAME)),
                    minorUnitScale = requireNotNull(record.get(WALLET_CURRENCY.MINOR_UNIT_SCALE)).toInt(),
                    enabled = requireNotNull(record.get(WALLET_CURRENCY.ENABLED)),
                )
            }
}
