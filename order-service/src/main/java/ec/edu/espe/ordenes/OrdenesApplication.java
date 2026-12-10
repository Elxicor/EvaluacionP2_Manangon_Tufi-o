package ec.edu.espe.ordenes;

import ec.edu.espe.ordenes.seguridad.AutenticacionInterceptor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Map;

@SpringBootApplication
@RestController
public class OrdenesApplication implements WebMvcConfigurer {

    private final AutenticacionInterceptor autenticacion;

    public OrdenesApplication(AutenticacionInterceptor autenticacion) {
        this.autenticacion = autenticacion;
    }

    public static void main(String[] args) {
        SpringApplication.run(OrdenesApplication.class, args);
    }

    // Toda ruta de ordenes exige un token validado por el servicio de usuarios.
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(autenticacion).addPathPatterns("/api/v1/orders", "/api/v1/orders/**");
    }

    // Publico, solo para el healthcheck de Docker y del gateway.
    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "service", "order-service");
    }
}
