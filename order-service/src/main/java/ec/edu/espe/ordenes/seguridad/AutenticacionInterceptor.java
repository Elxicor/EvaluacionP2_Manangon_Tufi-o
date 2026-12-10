package ec.edu.espe.ordenes.seguridad;

import ec.edu.espe.ordenes.error.ApiException;
import ec.edu.espe.ordenes.externos.ServiciosExternos;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Autentica cada peticion antes del controlador. La identidad del cliente sale
 * SIEMPRE del token validado, nunca del cuerpo de la peticion.
 */
@Component
public class AutenticacionInterceptor implements HandlerInterceptor {

    public static final String USUARIO = "usuarioAutenticado";
    public static final String TOKEN = "tokenAcceso";

    private final ServiciosExternos servicios;

    public AutenticacionInterceptor(ServiciosExternos servicios) {
        this.servicios = servicios;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String cabecera = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (cabecera == null || !cabecera.regionMatches(true, 0, "Bearer ", 0, 7)
                || cabecera.length() > 4096 || cabecera.substring(7).isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Se requiere un token Bearer");
        }
        String token = cabecera.substring(7).trim();
        request.setAttribute(USUARIO, servicios.validarToken(token));
        request.setAttribute(TOKEN, token);
        return true;
    }
}
