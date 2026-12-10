package ec.edu.espe.ordenes.externos;

import ec.edu.espe.ordenes.seguridad.UsuarioAutenticado;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiciosExternosTest {

    private static final UUID ID = UUID.randomUUID();

    private static ServiciosExternos.Producto producto(UUID id, String nombre, String precio, Integer stock) {
        return new ServiciosExternos.Producto(id, "SKU-1", nombre, new BigDecimal(precio), stock, true);
    }

    @Test
    void aceptaElProductoSolicitado() {
        assertTrue(producto(ID, "Laptop", "1200.00", 5).esValido(ID));
    }

    @Test
    void rechazaRespuestasQueNoCorrespondenONoCabenEnLaBase() {
        assertFalse(producto(UUID.randomUUID(), "Laptop", "10", 5).esValido(ID), "otro producto");
        assertFalse(producto(ID, " ", "10", 5).esValido(ID), "sin nombre");
        assertFalse(producto(ID, "x".repeat(151), "10", 5).esValido(ID), "nombre demasiado largo");
        assertFalse(producto(ID, "Laptop", "10.005", 5).esValido(ID), "mas de dos decimales");
        assertFalse(producto(ID, "Laptop", "1000001", 5).esValido(ID), "precio fuera de limite");
        assertFalse(producto(ID, "Laptop", "10", -1).esValido(ID), "stock negativo");
    }

    @Test
    void rechazaUsuarioSinIdentidadORoles() {
        assertTrue(new UsuarioAutenticado(ID, "ana", List.of()).esValido());
        assertFalse(new UsuarioAutenticado(null, "ana", List.of()).esValido());
        assertFalse(new UsuarioAutenticado(ID, "ana", null).esValido());
    }
}
