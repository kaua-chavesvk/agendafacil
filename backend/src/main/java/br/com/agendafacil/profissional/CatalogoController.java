package br.com.agendafacil.profissional;

import static br.com.agendafacil.profissional.CatalogoDtos.DadosBloqueio;
import static br.com.agendafacil.profissional.CatalogoDtos.DadosPerfil;
import static br.com.agendafacil.profissional.CatalogoDtos.DadosServico;
import static br.com.agendafacil.profissional.CatalogoDtos.Oferta;
import static br.com.agendafacil.profissional.CatalogoDtos.Pausa;
import static br.com.agendafacil.profissional.CatalogoDtos.PerfilPublicado;
import static br.com.agendafacil.profissional.CatalogoDtos.Semana;
import br.com.agendafacil.shared.Pagina;
import br.com.agendafacil.usuario.Usuario;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/profissionais")
public class CatalogoController {
    private final CatalogoService catalogo;

    private final OfertasService ofertas;
    private final AgendaService agenda;

    public CatalogoController(CatalogoService catalogo, OfertasService ofertas, AgendaService agenda) {
        this.ofertas = ofertas;
        this.agenda = agenda;
        this.catalogo = catalogo;
    }

    @GetMapping
    Pagina<PerfilPublicado> listar(Pageable pagina, @RequestParam(defaultValue = "") String busca) {
        return Pagina.de(catalogo.listar(pagina, busca));
    }

    @GetMapping("/{id}")
    PerfilPublicado consultar(@PathVariable Long id) {
        return catalogo.consultar(id);
    }

    @GetMapping("/{id}/servicos")
    Pagina<Oferta> servicos(@PathVariable Long id, Pageable pagina) {
        return Pagina.de(ofertas.listarServicos(id, pagina));
    }

    @GetMapping("/me")
    ResponseEntity<PerfilPublicado> meuPerfil(@AuthenticationPrincipal Usuario usuario) {
        return catalogo.meuPerfil(usuario.getId()).map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping("/me")
    PerfilPublicado salvarPerfil(@AuthenticationPrincipal Usuario usuario, @Valid @RequestBody DadosPerfil dados) {
        return catalogo.salvarPerfil(usuario.getId(), dados);
    }

    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirPerfil(@AuthenticationPrincipal Usuario usuario) {
        catalogo.excluirPerfil(usuario.getId());
    }

    @GetMapping("/me/disponibilidades")
    Semana semana(@AuthenticationPrincipal Usuario usuario) {
        return agenda.semana(usuario.getId());
    }

    @PutMapping("/me/disponibilidades")
    Semana substituirSemana(@AuthenticationPrincipal Usuario usuario, @Valid @RequestBody Semana dados) {
        return agenda.substituirSemana(usuario.getId(), dados);
    }

    @GetMapping("/me/bloqueios")
    Pagina<Pausa> bloqueios(@AuthenticationPrincipal Usuario usuario, Pageable pagina) {
        return Pagina.de(agenda.meusBloqueios(usuario.getId(), pagina));
    }

    @GetMapping("/me/servicos")
    Pagina<Oferta> meusServicos(@AuthenticationPrincipal Usuario usuario, Pageable pagina) {
        return Pagina.de(ofertas.meusServicos(usuario.getId(), pagina));
    }

    @PatchMapping("/me/servicos/{id}/ativo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void ativar(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id, @RequestParam boolean ativo) {
        ofertas.ativar(usuario.getId(), id, ativo);
    }

    @PostMapping("/me/servicos")
    @ResponseStatus(HttpStatus.CREATED)
    Oferta criarServico(@AuthenticationPrincipal Usuario usuario, @Valid @RequestBody DadosServico dados) {
        return ofertas.salvarServico(usuario.getId(), null, dados);
    }

    @PutMapping("/me/servicos/{id}")
    Oferta editarServico(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
        @Valid @RequestBody DadosServico dados) {
        return ofertas.salvarServico(usuario.getId(), id, dados);
    }

    @DeleteMapping("/me/servicos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirServico(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        ofertas.excluirServico(usuario.getId(), id);
    }

    @PostMapping("/me/bloqueios")
    @ResponseStatus(HttpStatus.CREATED)
    Pausa criarBloqueio(@AuthenticationPrincipal Usuario usuario, @Valid @RequestBody DadosBloqueio dados) {
        return agenda.salvarBloqueio(usuario.getId(), null, dados);
    }

    @PutMapping("/me/bloqueios/{id}")
    Pausa editarBloqueio(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id,
        @Valid @RequestBody DadosBloqueio dados) {
        return agenda.salvarBloqueio(usuario.getId(), id, dados);
    }

    @DeleteMapping("/me/bloqueios/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirBloqueio(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        agenda.excluirBloqueio(usuario.getId(), id);
    }
}
