package com.vibewallet

import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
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

    @Test
    fun `each domain module accesses only its own generated jooq schema`() {
        val mainClasses =
            ClassFileImporter()
                .withImportOption(ImportOption.DoNotIncludeTests())
                .importPackages("com.vibewallet")

        val modulePackageToSchema =
            mapOf(
                "audit" to "audit",
                "bankstub" to "bank_stub",
                "identity" to "identity",
                "kyc" to "kyc",
                "ledger" to "ledger",
                "operations" to "operations",
                "owners" to "owners",
                "pricing" to "pricing",
                "settlement" to "settlement",
                "wallets" to "wallets",
            )

        noClasses()
            .that()
            .resideInAPackage("com.vibewallet.api..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("vibewallet.jooq..")
            .check(mainClasses)

        modulePackageToSchema.forEach { (modulePackage, ownedSchema) ->
            val foreignSchemas =
                modulePackageToSchema.values
                    .filter { it != ownedSchema }
                    .map { "vibewallet.jooq.$it.." }
                    .toTypedArray()

            noClasses()
                .that()
                .resideInAPackage("com.vibewallet.$modulePackage..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(*foreignSchemas)
                .check(mainClasses)
        }
    }
}
