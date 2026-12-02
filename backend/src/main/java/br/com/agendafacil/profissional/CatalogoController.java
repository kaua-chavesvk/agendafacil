package br.com.agendafacil.profissional;

import static br.com.agendafacil.profissional.CatalogoDtos.*;
import br.com.agendafacil.usuario.Usuario;
import jakarta.validation.Valid;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/profissionais")
public class CatalogoController {
    private final CatalogoService catalogo;

    public CatalogoController(CatalogoService catalogo) {
        this.catalogo = catalogo;
    }

    @GetMapping
    Page<Perfil> listar(Pageable pagina) {
        return catalogo.listar(pagina);
    }

    @GetMapping("/{id}")
    Perfil consultar(@PathVariable Long id) {
        return catalogo.consultar(id);
    }

    @GetMapping("/{id}/servicos")
    Page<Oferta> servicos(@PathVariable Long id, Pageable pagina) {
        return catalogo.listarServicos(id, pagina);
    }

    @GetMapping("/me")
    ResponseEntity<Perfil> meuPerfil(@AuthenticationPrincipal Usuario usuario) {
        return catalogo.meuPerfil(usuario.getId()).map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping("/me")
    Perfil salvarPerfil(@AuthenticationPrincipal Usuario usuario, @Valid @RequestBody DadosPerfil dados) {
        return catalogo.salvarPerfil(usuario.getId(), dados);
    }

    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirPerfil(@AuthenticationPrincipal Usuario usuario) {
        catalogo.excluirPerfil(usuario.getId());
    }

    @GetMapping("/me/disponibilidades")
    Semana semana(@AuthenticationPrincipal Usuario usuario) {
        return catalogo.semana(usuario.getId());
    }

    @PutMapping("/me/disponibilidades")
    Semana substituirSemana(@AuthenticationPrincipal Usuario usuario, @Valid @RequestBody Semana dados) {
        return catalogo.substituirSemana(usuario.getId(), dados);
    }

    @GetMapping("/me/bloqueios")
    Page<Pausa> bloqueios(@AuthenticationPrincipal Usuario usuario, Pageable pagina) {
        return catalogo.meusBloqueios(usuario.getId(), pagina);
    }

    @PostMapping("/me/servicos")
    @ResponseStatus(HttpStatus.CREATED)
    Oferta criarServico(@AuthenticationPrincipal Usuario usuario, @Valid @RequestBody DadosServico dados) {
        return catalogo.salvarServico(usuario.getId(), null, dados);
    }

    @PutMapping("/me/servicos/{id}")
    Oferta editarServico(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
        @Valid @RequestBody DadosServico dados) {
        return catalogo.salvarServico(usuario.getId(), id, dados);
    }

    @DeleteMapping("/me/servicos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirServico(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        catalogo.excluirServico(usuario.getId(), id);
    }

    @PostMapping("/me/bloqueios")
    @ResponseStatus(HttpStatus.CREATED)
    Pausa criarBloqueio(@AuthenticationPrincipal Usuario usuario, @Valid @RequestBody DadosBloqueio dados) {
        return catalogo.salvarBloqueio(usuario.getId(), null, dados);
    }

    @PutMapping("/me/bloqueios/{id}")
    Pausa editarBloqueio(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
        @Valid @RequestBody DadosBloqueio dados) {
        return catalogo.salvarBloqueio(usuario.getId(), id, dados);
    }

    @DeleteMapping("/me/bloqueios/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirBloqueio(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        catalogo.excluirBloqueio(usuario.getId(), id);
    }
}
