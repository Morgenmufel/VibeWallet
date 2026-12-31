package com.vibewallet.identity

/** Read-only catalog of configured security roles. */
interface SecurityRoleCatalog {
    fun findAll(): List<SecurityRole>
}
