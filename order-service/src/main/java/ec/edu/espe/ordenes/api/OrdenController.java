package ec.edu.espe.ordenes.api;

import ec.edu.espe.ordenes.api.Dtos.CambioEstado;
import ec.edu.espe.ordenes.api.Dtos.CrearOrden;
import ec.edu.espe.ordenes.api.Dtos.OrdenRespuesta;
import ec.edu.espe.ordenes.api.Dtos.Pagina;
import ec.edu.espe.ordenes.error.ApiException;
import ec.edu.espe.ordenes.seguridad.AutenticacionInterceptor;
import ec.edu.espe.ordenes.seguridad.UsuarioAutenticado;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static ec.edu.espe.ordenes.seguridad.UsuarioAutenticado.ADMIN;
import static ec.edu.espe.ordenes.seguridad.UsuarioAutenticado.CLIENTE;
import static ec.edu.espe.ordenes.seguridad.UsuarioAutenticado.OPERADOR;

/**
 * Permisos:
 * CLIENTE  -> crea ordenes, ve y cancela (si PENDING) solo las suyas.
 * OPERADOR -> ve todas y cambia su estado (nunca las propias).
 * ADMIN    -> lo mismo que OPERADOR y ademas eliminacion logica.
 */
@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Órdenes", description = "Crear, consultar, cambiar de estado, cancelar y eliminar pedidos")
public class OrdenController {

    private final OrdenService servicio;

    public OrdenController(OrdenService servicio) {
        this.servicio = servicio;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrdenRespuesta crear(@Valid @RequestBody CrearOrden solicitud,
                                @RequestAttribute(AutenticacionInterceptor.USUARIO) UsuarioAutenticado usuario,
                                @RequestAttribute(AutenticacionInterceptor.TOKEN) String token) {
        exigir(usuario, CLIENTE);
        return servicio.crear(solicitud, usuario, token);
    }

    @GetMapping
    public Pagina<OrdenRespuesta> listar(@RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @RequestAttribute(AutenticacionInterceptor.USUARIO) UsuarioAutenticado usuario) {
        exigir(usuario, CLIENTE, OPERADOR, ADMIN);
        return servicio.listar(usuario, page, size);
    }

    @GetMapping("/{id}")
    public OrdenRespuesta obtener(@PathVariable UUID id,
                                  @RequestAttribute(AutenticacionInterceptor.USUARIO) UsuarioAutenticado usuario) {
        exigir(usuario, CLIENTE, OPERADOR, ADMIN);
        return servicio.obtener(id, usuario);
    }

    @PatchMapping("/{id}/status")
    public OrdenRespuesta cambiarEstado(@PathVariable UUID id, @Valid @RequestBody CambioEstado cambio,
                                        @RequestAttribute(AutenticacionInterceptor.USUARIO) UsuarioAutenticado usuario) {
        exigir(usuario, OPERADOR, ADMIN);
        return servicio.cambiarEstado(id, cambio.estado(), usuario);
    }

    @PostMapping("/{id}/cancel")
    public OrdenRespuesta cancelar(@PathVariable UUID id,
                                   @RequestAttribute(AutenticacionInterceptor.USUARIO) UsuarioAutenticado usuario) {
        exigir(usuario, CLIENTE);
        return servicio.cancelarPropia(id, usuario);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable UUID id,
                         @RequestAttribute(AutenticacionInterceptor.USUARIO) UsuarioAutenticado usuario) {
        exigir(usuario, ADMIN);
        servicio.eliminar(id, usuario);
    }

    private static void exigir(UsuarioAutenticado usuario, String... roles) {
        if (!usuario.tieneRol(roles)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "No posee los roles requeridos para esta operacion");
        }
    }
}
