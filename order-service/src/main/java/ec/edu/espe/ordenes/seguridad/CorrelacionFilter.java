package ec.edu.espe.ordenes.seguridad;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/** Identificador de correlacion: aparece en cada linea de log y en la respuesta (X-Request-ID). */
@Component
public class CorrelacionFilter extends OncePerRequestFilter {

    public static final String CABECERA = "X-Request-ID";
    public static final String CLAVE = "requestId";

    // Lista blanca: un valor libre permitiria inyectar lineas falsas en los logs.
    private static final Pattern VALIDO = Pattern.compile("[A-Za-z0-9-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain cadena)
            throws ServletException, IOException {
        String id = request.getHeader(CABECERA);
        if (id == null || !VALIDO.matcher(id).matches()) {
            id = UUID.randomUUID().toString();
        }
        MDC.put(CLAVE, id);
        response.setHeader(CABECERA, id);
        try {
            cadena.doFilter(request, response);
        } finally {
            MDC.remove(CLAVE);
        }
    }
}
