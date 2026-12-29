package com.vibewallet.api.internal

import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
internal class OpenApiConfiguration {
    @Bean
    fun vibeWalletOpenApi(): OpenAPI =
        OpenAPI()
            .info(
                Info()
                    .title("VibeWallet Core API")
                    .version("v1")
                    .description("Modular monolith core for wallets, double-entry ledger, KYC, and settlement."),
            )
}
