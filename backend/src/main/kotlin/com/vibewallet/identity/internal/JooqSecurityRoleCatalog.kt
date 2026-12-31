package com.vibewallet.identity.internal

import com.vibewallet.identity.SecurityRole
import com.vibewallet.identity.SecurityRoleCatalog
import com.vibewallet.identity.SecurityRoleCode
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import vibewallet.jooq.identity.tables.references.SECURITY_ROLE

@Repository
internal class JooqSecurityRoleCatalog(
    private val dslContext: DSLContext,
) : SecurityRoleCatalog {
    @Transactional(readOnly = true)
    override fun findAll(): List<SecurityRole> =
        dslContext
            .select(
                SECURITY_ROLE.CODE,
                SECURITY_ROLE.LABEL,
                SECURITY_ROLE.DESCRIPTION,
            ).from(SECURITY_ROLE)
            .orderBy(SECURITY_ROLE.CODE.asc())
            .fetch { record ->
                SecurityRole(
                    code = SecurityRoleCode.valueOf(requireNotNull(record.get(SECURITY_ROLE.CODE))),
                    label = requireNotNull(record.get(SECURITY_ROLE.LABEL)),
                    description = requireNotNull(record.get(SECURITY_ROLE.DESCRIPTION)),
                )
            }
}
