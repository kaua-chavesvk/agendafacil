package br.com.agendafacil.profissional;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.*;

public interface ProfissionalRepository extends JpaRepository<Profissional, Long> {
    Optional<Profissional> findByUsuarioId(Long usuarioId);

    @EntityGraph(attributePaths = "usuario")
    Page<Profissional> findByAtivoTrue(Pageable pageable);
}
