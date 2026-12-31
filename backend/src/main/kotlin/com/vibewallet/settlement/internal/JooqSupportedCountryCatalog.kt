package com.vibewallet.settlement.internal

import com.vibewallet.settlement.SupportedCountry
import com.vibewallet.settlement.SupportedCountryCatalog
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import vibewallet.jooq.settlement.tables.references.SUPPORTED_COUNTRY

@Repository
internal class JooqSupportedCountryCatalog(
    private val dslContext: DSLContext,
) : SupportedCountryCatalog {
    @Transactional(readOnly = true)
    override fun findEnabledCountries(): List<SupportedCountry> =
        dslContext
            .select(
                SUPPORTED_COUNTRY.CODE,
                SUPPORTED_COUNTRY.NAME,
                SUPPORTED_COUNTRY.DEFAULT_CURRENCY_CODE,
                SUPPORTED_COUNTRY.ENABLED,
            ).from(SUPPORTED_COUNTRY)
            .where(SUPPORTED_COUNTRY.ENABLED.isTrue)
            .orderBy(SUPPORTED_COUNTRY.CODE.asc())
            .fetch { record ->
                SupportedCountry(
                    code = requireNotNull(record.get(SUPPORTED_COUNTRY.CODE)),
                    name = requireNotNull(record.get(SUPPORTED_COUNTRY.NAME)),
                    defaultCurrencyCode = requireNotNull(record.get(SUPPORTED_COUNTRY.DEFAULT_CURRENCY_CODE)),
                    enabled = requireNotNull(record.get(SUPPORTED_COUNTRY.ENABLED)),
                )
            }
}
