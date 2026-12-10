package ec.edu.espe.ordenes;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * Documentación OpenAPI del servicio de órdenes.
 * El candado de "Authorize" pide el mismo Bearer (JWT) que emite el servicio de usuarios.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "Order Service", version = "1.0",
                description = "Microservicio de órdenes de SecureShop. Toda ruta exige un token Bearer validado contra el servicio de usuarios."),
        security = @SecurityRequirement(name = "bearerAuth"))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {
}
