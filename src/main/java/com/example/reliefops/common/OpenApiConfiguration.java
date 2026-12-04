package com.example.reliefops.common;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class OpenApiConfiguration {
    @Bean
    OpenAPI reliefOpsApi() {
        return new OpenAPI().info(new Info()
                .title("ReliefOps API")
                .version("0.0.1-SNAPSHOT")
                .description("Incident coordination and relief-request tracking. "
                        + "Requests may be ungrouped or linked to an incident. "
                        + "Status flow: OPEN → IN_PROGRESS → FULFILLED; OPEN or IN_PROGRESS → CANCELLED. "
                        + "Repeating the current status is a no-op. "
                        + "Local demonstration without authentication. Try it out sends real requests "
                        + "and changes the connected database."));
    }
}
