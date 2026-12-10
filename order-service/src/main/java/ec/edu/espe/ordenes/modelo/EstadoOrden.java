package ec.edu.espe.ordenes.modelo;

import java.util.Set;

/** Maquina de estados de la orden: el cliente nunca elige el estado, solo el servidor lo cambia. */
public enum EstadoOrden {
    PENDING, CONFIRMED, COMPLETED, CANCELLED;

    public boolean puedePasarA(EstadoOrden destino) {
        return switch (this) {
            case PENDING -> Set.of(CONFIRMED, CANCELLED).contains(destino);
            case CONFIRMED -> Set.of(COMPLETED, CANCELLED).contains(destino);
            case COMPLETED, CANCELLED -> false;
        };
    }
}
