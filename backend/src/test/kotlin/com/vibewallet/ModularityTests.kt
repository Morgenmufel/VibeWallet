package com.vibewallet

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.modulith.core.ApplicationModules

class ModularityTests {
    @Test
    fun `application modules verify cleanly without cyclic or illegal dependencies`() {
        val modules = ApplicationModules.of(VibeWalletApplication::class.java)

        modules.verify()

        val moduleIds = modules.map { it.identifier.toString() }
        assertThat(moduleIds).containsExactlyInAnyOrder(
            "api",
            "audit",
            "bank_stub",
            "identity",
            "kyc",
            "ledger",
            "operations",
            "owners",
            "pricing",
            "settlement",
            "wallets",
        )
    }
}
