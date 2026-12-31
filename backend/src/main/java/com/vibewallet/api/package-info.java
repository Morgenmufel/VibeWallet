@org.springframework.modulith.ApplicationModule(
    id = "api",
    displayName = "API",
    allowedDependencies = {
        "identity",
        "owners",
        "kyc",
        "wallets",
        "ledger",
        "pricing",
        "operations",
        "settlement",
        "bank_stub",
        "audit"
    }
)
package com.vibewallet.api;
