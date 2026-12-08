package br.com.agendafacil.profissional;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfissionalRepository extends JpaRepository<Profissional, Long> {
    Optional<Profissional> findByUsuarioId(Long usuarioId);

    @EntityGraph(attributePaths = "usuario")
    @org.springframework.data.jpa.repository.Query("""
        select p from Profissional p where p.ativo=true and
        (locate(lower(:busca),lower(p.usuario.nome))>0 or locate(lower(:busca),lower(p.especialidade))>0)
        """)
    Page<Profissional> pesquisar(String busca, Pageable pagina);

    @EntityGraph(attributePaths = "usuario")
    Page<Profissional> findByAtivoTrue(Pageable pageable);
}
