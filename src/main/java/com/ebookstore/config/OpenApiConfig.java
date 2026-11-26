package com.ebookstore.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI ebookstoreOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("E-Bookstore API")
                        .version("1.0")
                        .description("""
                                REST API of the E-Bookstore e-commerce platform: browse and search the catalogue, \
                                manage a shopping cart, place orders, pay through a simulated gateway, redeem gift \
                                points, review order history, buy again, get recommendations and cancel orders \
                                within 48 hours.

                                **Authentication:** call `POST /api/v1/auth/login`, copy the `accessToken` and click \
                                **Authorize** to send it as `Bearer <token>`.""")
                        .license(new License().name("Apache 2.0").url("https://www.apache.org/licenses/LICENSE-2.0")))
                .addServersItem(new Server().url("http://localhost:8080").description("Local development"))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                        .name(BEARER_SCHEME)
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
