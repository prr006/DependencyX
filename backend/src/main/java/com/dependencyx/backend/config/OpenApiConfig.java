package com.dependencyx.backend.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI / Swagger configuration exposed at {@code /swagger-ui.html}.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI dependencyXOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("DependencyX API")
                        .description("REST API for analysing Maven dependencies: parsing pom.xml, "
                                + "persisting projects and checking dependency freshness against Maven Central.")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("DependencyX Team")
                                .email("support@dependencyx.dev"))
                        .license(new License()
                                .name("MIT")
                                .url("https://opensource.org/licenses/MIT")));
    }
}
