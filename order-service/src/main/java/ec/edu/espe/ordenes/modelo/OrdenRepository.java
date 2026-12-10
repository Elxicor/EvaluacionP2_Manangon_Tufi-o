package ec.edu.espe.ordenes.modelo;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OrdenRepository extends JpaRepository<Orden, UUID> {

    Optional<Orden> findByIdAndEliminadoEnIsNull(UUID id);

    Page<Orden> findByEliminadoEnIsNull(Pageable pagina);

    Page<Orden> findByUsuarioIdAndEliminadoEnIsNull(UUID usuarioId, Pageable pagina);

    long countByUsuarioIdAndEstadoAndEliminadoEnIsNull(UUID usuarioId, EstadoOrden estado);
}
