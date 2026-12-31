package com.vibewallet.identity

import java.util.UUID

data class AuthenticatedPrincipal(
    val principalId: UUID,
    val externalSubject: String,
    val kind: PrincipalKind,
    val roles: Set<SecurityRoleCode>,
)
