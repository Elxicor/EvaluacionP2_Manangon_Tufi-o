package ec.edu.espe.ordenes.error;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Respuestas de error uniformes (RFC 9457). Nunca se envia el stack trace ni
 * mensajes internos al cliente: el detalle tecnico queda solo en el log.
 * Los errores propios de Spring MVC (JSON malformado, UUID invalido, 404, 405)
 * los resuelve la clase base.
 */
@RestControllerAdvice
public class ManejadorErrores extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

    private static final Logger auditoria = LoggerFactory.getLogger("AUDITORIA");

    @ExceptionHandler(ApiException.class)
    ProblemDetail negocio(ApiException e, HttpServletRequest peticion) {
        // Sin cabeceras ni cuerpo: el rastro no debe contener tokens ni datos personales.
        auditoria.warn("PETICION_RECHAZADA status={} metodo={} ruta={}",
                e.getEstado().value(), peticion.getMethod(), peticion.getRequestURI());
        return ProblemDetail.forStatusAndDetail(e.getEstado(), e.getMessage());
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail concurrencia() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "La orden fue modificada por otra operacion, vuelva a consultarla");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail inesperado(Exception e) {
        log.error("Error no controlado", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno del servidor");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> campos = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(f -> campos.putIfAbsent(f.getField(), f.getDefaultMessage()));
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Datos de entrada invalidos");
        problema.setProperty("campos", campos);
        return ResponseEntity.badRequest().body(problema);
    }
}
