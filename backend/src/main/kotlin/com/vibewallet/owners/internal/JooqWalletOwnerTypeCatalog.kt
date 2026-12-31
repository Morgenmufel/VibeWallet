package com.vibewallet.owners.internal

import com.vibewallet.owners.WalletOwnerType
import com.vibewallet.owners.WalletOwnerTypeCatalog
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import vibewallet.jooq.owners.tables.references.WALLET_OWNER_TYPE

@Repository
internal class JooqWalletOwnerTypeCatalog(
    private val dslContext: DSLContext,
) : WalletOwnerTypeCatalog {
    @Transactional(readOnly = true)
    override fun findEnabledWalletOwnerTypes(): List<WalletOwnerType> =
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
