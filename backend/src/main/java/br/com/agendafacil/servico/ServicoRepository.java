package br.com.agendafacil.servico;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import org.springframework.data.domain.*;

public interface ServicoRepository extends JpaRepository<Servico, Long> {
    Page<Servico> findByProfissionalIdAndAtivoTrue(Long profissionalId, Pageable pageable);
    Page<Servico> findByProfissionalId(Long profissionalId, Pageable pageable);
    Optional<Servico> findByIdAndProfissionalId(Long id, Long profissionalId);
}
