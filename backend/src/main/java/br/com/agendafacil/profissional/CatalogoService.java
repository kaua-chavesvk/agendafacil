package br.com.agendafacil.profissional;

import static br.com.agendafacil.profissional.CatalogoDtos.*;

import br.com.agendafacil.disponibilidade.*;
import br.com.agendafacil.servico.*;
import br.com.agendafacil.usuario.Usuario;
import br.com.agendafacil.shared.exception.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.ZoneId;

@Service
@Transactional(readOnly = true)
public class CatalogoService {
    private final ProfissionalRepository perfis;
    private final EntityManager entidades;

    public CatalogoService(ProfissionalRepository perfis, EntityManager entidades) {
        this.perfis = perfis;
        this.entidades = entidades;
    }

    public Page<PerfilPublicado> listar(Pageable pagina) {
        return perfis.findAllBy(ordenarPorId(pagina)).map(PerfilPublicado::de);
    }

    public PerfilPublicado consultar(Long id) {
        return PerfilPublicado.de(perfis.findById(id).orElseThrow(() -> ausente("Perfil")));
    }

    public Optional<PerfilPublicado> meuPerfil(Long usuarioId) {
        return perfis.findByUsuarioId(usuarioId).map(PerfilPublicado::de);
    }

    @Transactional
    public PerfilPublicado salvarPerfil(Long usuarioId, DadosPerfil dados) {
        Usuario titular = bloquearTitular(usuarioId);
        Profissional perfil = perfis.findByUsuarioId(usuarioId).orElseGet(() -> new Profissional(titular));
        if (dados.fuso() != null) {
            if (!ZoneId.getAvailableZoneIds().contains(dados.fuso()))
                throw invalido("Informe um fuso horário IANA válido.");
            perfil.alterarFuso(dados.fuso());
        }
        perfil.editar(dados.especialidade(), dados.bio());
        return PerfilPublicado.de(perfis.save(perfil));
    }

    @Transactional
    public void excluirPerfil(Long usuarioId) {
        perfis.delete(perfilParaEdicao(usuarioId));
    }

    boolean existe(Long id) { return perfis.existsById(id); }

    private Usuario bloquearTitular(Long usuarioId) {
        return entidades.find(Usuario.class, usuarioId, LockModeType.PESSIMISTIC_WRITE);
    }

    Profissional perfilParaEdicao(Long usuarioId) {
        bloquearTitular(usuarioId);
        return perfilDoUsuario(usuarioId);
    }

    Profissional perfilDoUsuario(Long usuarioId) {
        return perfis.findByUsuarioId(usuarioId).orElseThrow(() -> ausente("Perfil"));
    }

    static Pageable ordenarPorId(Pageable pagina) {
        return PageRequest.of(pagina.getPageNumber(), pagina.getPageSize(), Sort.by("id"));
    }

    static ApiException ausente(String recurso) {
        return new ApiException(HttpStatus.NOT_FOUND, new ErroApi("NAO_ENCONTRADO", recurso + " não encontrado."));
    }

    static ApiException invalido(String mensagem) {
        return new ApiException(HttpStatus.BAD_REQUEST, new ErroApi("INTERVALO_INVALIDO", mensagem));
    }
}
