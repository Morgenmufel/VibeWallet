@org.springframework.modulith.ApplicationModule(
    id = "operations",
    displayName = "Operations",
    allowedDependencies = {"owners", "wallets", "pricing", "ledger", "settlement"}
)
package com.vibewallet.operations;
