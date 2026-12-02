package br.com.agendafacil.disponibilidade;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DisponibilidadeRepository extends JpaRepository<Disponibilidade, Long> {
    List<Disponibilidade> findByProfissionalIdOrderByDiaSemanaAscHoraInicioAsc(Long profissionalId);
    void deleteByProfissionalId(Long profissionalId);
}
