package com.kakum.lodge.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(
        title = "Kakum Lodge API",
        version = "1.1.0",
        description = "Cabins and bookings for Kakum Lodge, including retry-safe guest booking."))
public class OpenApiConfig {
}
