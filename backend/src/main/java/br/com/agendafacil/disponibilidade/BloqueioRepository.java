package br.com.agendafacil.disponibilidade;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import org.springframework.data.domain.*;

public interface BloqueioRepository extends JpaRepository<Bloqueio, Long> {
    Page<Bloqueio> findByProfissionalId(Long profissionalId, Pageable pageable);
    Optional<Bloqueio> findByIdAndProfissionalId(Long id, Long profissionalId);
}
