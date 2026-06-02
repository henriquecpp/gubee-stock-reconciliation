package com.gubee.stock.reconciliation.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
		info = @Info(
				title = "Gubee Stock Reconciliation API",
				version = "v1",
				description = "Receives marketplace stock/order events, reconciles balances and exposes audit history."
		)
)
class OpenApiConfig {
}
