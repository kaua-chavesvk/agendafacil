package br.com.agendafacil.disponibilidade;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BloqueioRepository extends JpaRepository<Bloqueio, Long> {
    Page<Bloqueio> findByProfissionalId(Long profissionalId, Pageable pageable);
    Optional<Bloqueio> findByIdAndProfissionalId(Long id, Long profissionalId);
}
