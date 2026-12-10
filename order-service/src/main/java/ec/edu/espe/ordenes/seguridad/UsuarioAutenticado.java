package ec.edu.espe.ordenes.seguridad;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.UUID;

/** Respuesta de GET /api/v1/auth/me del servicio de usuarios. Los roles salen de su BD, no del JWT. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UsuarioAutenticado(UUID userId, String username, List<String> roles) {

    public static final String ADMIN = "ADMIN";
    public static final String OPERADOR = "OPERADOR";
    public static final String CLIENTE = "CLIENTE";

    public boolean esValido() {
        return userId != null && roles != null;
    }

    public boolean tieneRol(String... buscados) {
        if (roles == null) return false;
        for (String buscado : buscados) {
            for (String rol : roles) {
                if (rol != null && rol.trim().equalsIgnoreCase(buscado)) return true;
            }
        }
        return false;
    }

    public boolean esPersonal() {
        return tieneRol(ADMIN, OPERADOR);
    }
}
