package ec.edu.espe.ordenes.api;

import ec.edu.espe.ordenes.modelo.DetalleOrden;
import ec.edu.espe.ordenes.modelo.EstadoOrden;
import ec.edu.espe.ordenes.modelo.Orden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Contratos de entrada/salida. Lista blanca: el cliente solo envia productoId y
 * cantidad. Precio, nombre, SKU, total, estado y usuario los pone el servidor;
 * cualquier campo extra (p. ej. "total" o "estado") se rechaza con 400.
 */
public final class Dtos {

    private Dtos() {
    }

    public record ItemSolicitado(
            @NotNull UUID productoId,
            @NotNull @Min(1) @Max(100) Integer cantidad) {
    }

    public record CrearOrden(
            @Size(max = 500) String observaciones,
            @NotEmpty @Size(max = 50) List<@Valid @NotNull ItemSolicitado> items) {
    }

    public record CambioEstado(@NotNull EstadoOrden estado) {
    }

    public record DetalleRespuesta(UUID id, UUID productoId, String nombre, String sku,
                                   BigDecimal precioUnitario, Integer cantidad, BigDecimal subtotal) {
        static DetalleRespuesta de(DetalleOrden d) {
            return new DetalleRespuesta(d.getId(), d.getProductId(), d.getProductName(), d.getProductSku(),
                    d.getUnitPrice(), d.getQuantity(), d.getSubtotal());
        }
    }

    public record OrdenRespuesta(UUID id, UUID clienteId, EstadoOrden estado, String observaciones,
                                 BigDecimal total, List<DetalleRespuesta> detalles, UUID actualizadoPor,
                                 Integer version, Instant creadoEn, Instant actualizadoEn) {
        public static OrdenRespuesta de(Orden o) {
            return new OrdenRespuesta(o.getId(), o.getUsuarioId(), o.getEstado(), o.getObservaciones(),
                    o.getTotal(), o.getDetalles().stream().map(DetalleRespuesta::de).toList(),
                    o.getActualizadoPor(), o.getVersion(), o.getCreadoEn(), o.getActualizadoEn());
        }
    }

    public record Pagina<T>(List<T> contenido, int pagina, int tamanio, long totalElementos, int totalPaginas) {
        public static Pagina<OrdenRespuesta> de(Page<Orden> p) {
            return new Pagina<>(p.getContent().stream().map(OrdenRespuesta::de).toList(),
                    p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
        }
    }
}
