package com.vibewallet.owners.internal

import com.vibewallet.owners.OwnerReferenceCatalog
import com.vibewallet.owners.SupportedCountry
import com.vibewallet.owners.WalletOwnerType
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import vibewallet.jooq.owners.tables.references.SUPPORTED_COUNTRY
import vibewallet.jooq.owners.tables.references.WALLET_OWNER_TYPE

@Repository
internal class JooqOwnerReferenceCatalog(
    private val dslContext: DSLContext,
) : OwnerReferenceCatalog {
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

    @Transactional(readOnly = true)
    override fun findEnabledOwnerTypes(): List<WalletOwnerType> =
        dslContext
            .select(
                WALLET_OWNER_TYPE.ID,
                WALLET_OWNER_TYPE.CODE,
                WALLET_OWNER_TYPE.LABEL,
                WALLET_OWNER_TYPE.PERSONAL_REGISTRATION_ENABLED,
                WALLET_OWNER_TYPE.ENABLED,
            ).from(WALLET_OWNER_TYPE)
            .where(WALLET_OWNER_TYPE.ENABLED.isTrue)
            .orderBy(WALLET_OWNER_TYPE.CODE.asc())
            .fetch { record ->
                WalletOwnerType(
                    id = requireNotNull(record.get(WALLET_OWNER_TYPE.ID)),
                    code = requireNotNull(record.get(WALLET_OWNER_TYPE.CODE)),
                    label = requireNotNull(record.get(WALLET_OWNER_TYPE.LABEL)),
                    personalRegistrationEnabled =
                        requireNotNull(record.get(WALLET_OWNER_TYPE.PERSONAL_REGISTRATION_ENABLED)),
                    enabled = requireNotNull(record.get(WALLET_OWNER_TYPE.ENABLED)),
                )
            }
}
