package com.rajeshkawali.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI aiPlaygroundOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Enterprise AI Playground")
                        .description("""
                                Educational reference application demonstrating production AI engineering \
                                patterns with Spring AI and LangChain4j: chat, RAG, agents, multi-agent \
                                workflows, guardrails, observability, and more - one module at a time.""")
                        .version("v1")
                        .contact(new Contact().name("AI Playground").email("faijandeveloper@gmail.com"))
                        .license(new License().name("Apache 2.0").url("https://www.apache.org/licenses/LICENSE-2.0")));
    }
}
