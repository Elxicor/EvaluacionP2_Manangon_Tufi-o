package ec.edu.espe.ordenes.api;

import ec.edu.espe.ordenes.api.Dtos.CrearOrden;
import ec.edu.espe.ordenes.api.Dtos.ItemSolicitado;
import ec.edu.espe.ordenes.api.Dtos.OrdenRespuesta;
import ec.edu.espe.ordenes.api.Dtos.Pagina;
import ec.edu.espe.ordenes.error.ApiException;
import ec.edu.espe.ordenes.externos.ServiciosExternos;
import ec.edu.espe.ordenes.externos.ServiciosExternos.Producto;
import ec.edu.espe.ordenes.modelo.DetalleOrden;
import ec.edu.espe.ordenes.modelo.EstadoOrden;
import ec.edu.espe.ordenes.modelo.Orden;
import ec.edu.espe.ordenes.modelo.OrdenRepository;
import ec.edu.espe.ordenes.seguridad.UsuarioAutenticado;
import ec.edu.espe.ordenes.seguridad.CorrelacionFilter;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Service
public class OrdenService {

    private static final Logger auditoria = LoggerFactory.getLogger("AUDITORIA");
    private static final int TAMANIO_MAXIMO = 50;

    private final OrdenRepository ordenes;
    private final ServiciosExternos servicios;
    private final long maxPendientes;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaccion;

    public OrdenService(OrdenRepository ordenes, ServiciosExternos servicios,
                        @Value("${ordenes.max-pendientes-por-cliente}") long maxPendientes,
                        JdbcTemplate jdbc, PlatformTransactionManager gestor) {
        this.jdbc = jdbc;
        this.transaccion = new TransactionTemplate(gestor);
        this.ordenes = ordenes;
        this.servicios = servicios;
        this.maxPendientes = maxPendientes;
    }

    // Sin @Transactional a proposito: no se retiene una conexion de BD mientras se
    // consulta al servicio de productos. La transaccion se abre solo para guardar.
    public OrdenRespuesta crear(CrearOrden solicitud, UsuarioAutenticado cliente, String token) {
        Orden orden = new Orden();
        orden.setUsuarioId(cliente.userId());
        orden.setObservaciones(solicitud.observaciones());

        Set<UUID> vistos = new HashSet<>();
        for (ItemSolicitado item : solicitud.items()) {
            if (!vistos.add(item.productoId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "El producto " + item.productoId() + " esta repetido; aumente la cantidad");
            }
            Producto producto = servicios.producto(item.productoId(), token);
            if (!Boolean.TRUE.equals(producto.estado()) || producto.precioVenta() == null
                    || producto.precioVenta().signum() <= 0) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT,
                        "El producto " + item.productoId() + " no esta disponible para la venta");
            }
            if (producto.stock() == null || producto.stock() < item.cantidad()) {
                throw new ApiException(HttpStatus.CONFLICT, "Stock insuficiente para " + producto.nombre());
            }
            orden.agregarDetalle(new DetalleOrden(producto.id(), producto.nombre(), producto.sku(),
                    producto.precioVenta(), item.cantidad()));
        }

        return transaccion.execute(estado -> guardar(orden, cliente));
    }

    // Orden, items y auditoria se confirman o se revierten juntos.
    private OrdenRespuesta guardar(Orden orden, UsuarioAutenticado cliente) {
        // Bloquea la fila del cliente hasta el commit: contar e insertar no se intercala con otra peticion suya.
        jdbc.update("INSERT INTO order_locks (user_id) VALUES (UUID_TO_BIN(?)) ON DUPLICATE KEY UPDATE user_id = user_id",
                cliente.userId().toString());
        if (ordenes.countByUsuarioIdAndEstadoAndEliminadoEnIsNull(cliente.userId(), EstadoOrden.PENDING) >= maxPendientes) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "Tiene demasiadas ordenes pendientes; confirme o cancele alguna antes de crear otra");
        }
        Orden guardada = ordenes.saveAndFlush(orden);
        registrar("ORDEN_CREADA", guardada.getId(), cliente.userId(), "total=" + guardada.getTotal());
        auditarTrasCommit("ORDEN_CREADA orden={} cliente={} total={}", guardada.getId(), cliente.userId(), guardada.getTotal());
        return OrdenRespuesta.de(guardada);
    }

    private void registrar(String accion, UUID orden, UUID actor, String detalle) {
        jdbc.update("INSERT INTO audit_log (action, order_id, actor_id, detail, request_id) "
                        + "VALUES (?, UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?)",
                accion, orden.toString(), actor.toString(), detalle, MDC.get(CorrelacionFilter.CLAVE));
    }

    @Transactional(readOnly = true)
    public Pagina<OrdenRespuesta> listar(UsuarioAutenticado usuario, int pagina, int tamanio) {
        PageRequest pedido = PageRequest.of(Math.max(pagina, 0), Math.clamp(tamanio, 1, TAMANIO_MAXIMO),
                Sort.by(Sort.Direction.DESC, "creadoEn"));
        return Pagina.de(usuario.esPersonal()
                ? ordenes.findByEliminadoEnIsNull(pedido)
                : ordenes.findByUsuarioIdAndEliminadoEnIsNull(usuario.userId(), pedido));
    }

    @Transactional(readOnly = true)
    public OrdenRespuesta obtener(UUID id, UsuarioAutenticado usuario) {
        return OrdenRespuesta.de(buscarVisible(id, usuario));
    }

    @Transactional
    public OrdenRespuesta cambiarEstado(UUID id, EstadoOrden destino, UsuarioAutenticado personal) {
        Orden orden = buscar(id);
        // Separacion de funciones: quien tiene rol CLIENTE y OPERADOR no gestiona sus propias compras.
        if (orden.getUsuarioId().equals(personal.userId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "No puede gestionar el estado de sus propias ordenes");
        }
        transicion(orden, destino, personal);
        return OrdenRespuesta.de(orden);
    }

    @Transactional
    public OrdenRespuesta cancelarPropia(UUID id, UsuarioAutenticado cliente) {
        Orden orden = buscarVisible(id, cliente);
        // Un usuario cliente+operador ve las ordenes ajenas, pero cancelar es solo para su duenio.
        if (!orden.getUsuarioId().equals(cliente.userId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Solo puede cancelar sus propias ordenes");
        }
        if (orden.getEstado() != EstadoOrden.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Solo puede cancelar ordenes en estado PENDING");
        }
        transicion(orden, EstadoOrden.CANCELLED, cliente);
        return OrdenRespuesta.de(orden);
    }

    @Transactional
    public void eliminar(UUID id, UsuarioAutenticado admin) {
        Orden orden = buscar(id);
        orden.setEliminadoEn(Instant.now());
        orden.setActualizadoPor(admin.userId());
        registrar("ORDEN_ELIMINADA", id, admin.userId(), null);
        auditarTrasCommit("ORDEN_ELIMINADA orden={} por={}", id, admin.userId());
    }

    private void transicion(Orden orden, EstadoOrden destino, UsuarioAutenticado responsable) {
        EstadoOrden anterior = orden.getEstado();
        try {
            orden.cambiarEstado(destino, responsable.userId());
        } catch (IllegalStateException e) {
            throw new ApiException(HttpStatus.CONFLICT, e.getMessage());
        }
        registrar("ORDEN_ESTADO", orden.getId(), responsable.userId(), anterior + "->" + destino);
        auditarTrasCommit("ORDEN_ESTADO orden={} {}->{} por={}", orden.getId(), anterior, destino, responsable.userId());
    }

    // El evento de exito se escribe solo si la transaccion se confirma: un rollback no deja rastro falso.
    private static void auditarTrasCommit(String formato, Object... datos) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                auditoria.info(formato, datos);
            }
        });
    }

    private Orden buscar(UUID id) {
        return ordenes.findByIdAndEliminadoEnIsNull(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Orden no encontrada"));
    }

    // Un cliente que pide una orden ajena recibe 404, igual que si no existiera (evita IDOR y enumeracion).
    private Orden buscarVisible(UUID id, UsuarioAutenticado usuario) {
        Orden orden = buscar(id);
        if (!usuario.esPersonal() && !orden.getUsuarioId().equals(usuario.userId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Orden no encontrada");
        }
        return orden;
    }
}
