package ec.edu.espe.ordenes.modelo;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrdenTest {

    @Test
    void totalSeCalculaEnServidor() {
        Orden orden = new Orden();
        orden.agregarDetalle(new DetalleOrden(UUID.randomUUID(), "Laptop", "SKU-1", new BigDecimal("899.99"), 2));
        orden.agregarDetalle(new DetalleOrden(UUID.randomUUID(), "Mouse", "SKU-2", new BigDecimal("10.5"), 3));
        assertEquals(new BigDecimal("1831.48"), orden.getTotal());
    }

    @Test
    void soloTransicionesValidas() {
        Orden orden = new Orden();
        UUID operador = UUID.randomUUID();
        orden.cambiarEstado(EstadoOrden.CONFIRMED, operador);
        assertThrows(IllegalStateException.class, () -> orden.cambiarEstado(EstadoOrden.PENDING, operador));
        orden.cambiarEstado(EstadoOrden.COMPLETED, operador);
        assertThrows(IllegalStateException.class, () -> orden.cambiarEstado(EstadoOrden.CANCELLED, operador));
        assertEquals(operador, orden.getActualizadoPor());
    }
}
