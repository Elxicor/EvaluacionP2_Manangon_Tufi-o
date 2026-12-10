package ec.edu.espe.ordenes.externos;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.MDC;
import ec.edu.espe.ordenes.error.ApiException;
import ec.edu.espe.ordenes.seguridad.CorrelacionFilter;
import ec.edu.espe.ordenes.seguridad.UsuarioAutenticado;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;

/**
 * Llamadas sincronas a los otros microservicios. Cada uno tiene su propia BD,
 * asi que la integridad de user_id y product_id se garantiza preguntandole al
 * servicio duenio del dato. Timeouts cortos para no colgar Ordenes si otro cae.
 */
@Component
public class ServiciosExternos {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Producto(UUID id, String sku, String nombre,
                           @JsonProperty("precio_venta") BigDecimal precioVenta,
                           Integer stock, Boolean estado) {

        private static final BigDecimal PRECIO_MAXIMO = new BigDecimal("1000000");

        /** La respuesta debe ser del producto pedido y caber en las columnas donde se guarda. */
        boolean esValido(UUID solicitado) {
            return solicitado.equals(id)
                    && nombre != null && !nombre.isBlank() && nombre.length() <= 150
                    && sku != null && !sku.isBlank() && sku.length() <= 50
                    && precioVenta != null && precioVenta.stripTrailingZeros().scale() <= 2
                    && precioVenta.compareTo(PRECIO_MAXIMO) <= 0
                    && stock != null && stock >= 0
                    && estado != null;
        }
    }

    private final RestClient usuarios;
    private final RestClient productos;

    public ServiciosExternos(@Value("${servicios.usuarios-url}") String usuariosUrl,
                             @Value("${servicios.productos-url}") String productosUrl) {
        SimpleClientHttpRequestFactory tiempos = new SimpleClientHttpRequestFactory();
        tiempos.setConnectTimeout(Duration.ofSeconds(2));
        tiempos.setReadTimeout(Duration.ofSeconds(4));
        RestClient.Builder base = RestClient.builder().requestFactory(tiempos)
                .requestInitializer(peticion -> {
                    String id = MDC.get(CorrelacionFilter.CLAVE);
                    if (id != null) peticion.getHeaders().set(CorrelacionFilter.CABECERA, id);
                });
        this.usuarios = base.clone().baseUrl(usuariosUrl).build();
        this.productos = base.clone().baseUrl(productosUrl).build();
    }

    /** El servicio de usuarios verifica firma, expiracion, logout y que el usuario siga activo. */
    public UsuarioAutenticado validarToken(String token) {
        try {
            return usuarios.get().uri("/api/v1/auth/me")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .exchange((req, res) -> switch (res.getStatusCode().value()) {
                        case 200 -> {
                            UsuarioAutenticado usuario = res.bodyTo(UsuarioAutenticado.class);
                            if (usuario == null || !usuario.esValido()) {
                                throw new ApiException(HttpStatus.BAD_GATEWAY,
                                        "Respuesta no valida del servicio de usuarios");
                            }
                            yield usuario;
                        }
                        case 401 -> throw new ApiException(HttpStatus.UNAUTHORIZED, "Token invalido o sesion expirada");
                        case 403 -> throw new ApiException(HttpStatus.FORBIDDEN, "Acceso denegado");
                        default -> throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                                "Servicio de autenticacion no disponible");
                    });
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio de autenticacion no disponible");
        }
    }

    /** Se reenvia el token del cliente: el servicio de productos aplica su propio control de roles. */
    public Producto producto(UUID id, String token) {
        try {
            return productos.get().uri("/api/v1/products/{id}", id)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .exchange((req, res) -> switch (res.getStatusCode().value()) {
                        case 200 -> {
                            Producto producto = res.bodyTo(Producto.class);
                            if (producto == null || !producto.esValido(id)) {
                                throw new ApiException(HttpStatus.BAD_GATEWAY,
                                        "Respuesta no valida del servicio de productos");
                            }
                            yield producto;
                        }
                        case 404 -> throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT,
                                "El producto " + id + " no existe");
                        case 401, 403 -> throw new ApiException(HttpStatus.FORBIDDEN,
                                "No tiene permiso para consultar productos");
                        default -> throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                                "Servicio de productos no disponible");
                    });
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio de productos no disponible");
        }
    }
}
