package br.com.agendafacil.profissional;

import static br.com.agendafacil.profissional.CatalogoDtos.DadosPerfil;
import static br.com.agendafacil.profissional.CatalogoDtos.PerfilPublicado;
import br.com.agendafacil.shared.exception.ApiException;
import br.com.agendafacil.shared.exception.ErroApi;
import br.com.agendafacil.usuario.Usuario;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CatalogoService {
    private final ProfissionalRepository perfis;
    private final EntityManager entidades;

    public CatalogoService(ProfissionalRepository perfis, EntityManager entidades) {
        this.perfis = perfis;
        this.entidades = entidades;
    }

    public Page<PerfilPublicado> listar(Pageable pagina, String busca) {
        if (!busca.isBlank()) return perfis.pesquisar(busca.strip(), ordenarPorId(pagina)).map(PerfilPublicado::de);
        return perfis.findByAtivoTrue(ordenarPorId(pagina)).map(PerfilPublicado::de);
    }

    public PerfilPublicado consultar(Long id) {
        return PerfilPublicado.de(perfis.findById(id).filter(Profissional::isAtivo).orElseThrow(() -> ausente("Perfil")));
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
        perfil.setAtivo(true);
        perfil.editar(dados.especialidade(), dados.bio());
        return PerfilPublicado.de(perfis.save(perfil));
    }

    @Transactional
    public void excluirPerfil(Long usuarioId) {
        var perfil = perfilParaEdicao(usuarioId);
        var total = (Number) entidades.createNativeQuery("""
            SELECT count(*) FROM agendamento WHERE profissional_id=:id
              AND status='CONFIRMADO' AND fim > now()
            """).setParameter("id", perfil.getId()).getSingleResult();
        if (total.longValue() > 0) throw new ApiException(HttpStatus.CONFLICT,
            new ErroApi("PERFIL_COM_RESERVAS", "Cancele ou finalize os atendimentos em aberto antes de retirar o perfil."));
        if (temHistorico("profissional_id", perfil.getId())) perfil.setAtivo(false);
        else perfis.delete(perfil);
    }

    boolean temHistorico(String coluna, Long id) {
        String sql = switch (coluna) {
            case "profissional_id" -> "SELECT EXISTS(SELECT 1 FROM agendamento WHERE profissional_id=:id)";
            case "servico_id" -> "SELECT EXISTS(SELECT 1 FROM agendamento WHERE servico_id=:id)";
            default -> throw new IllegalArgumentException("Referência inválida");
        };
        return Boolean.TRUE.equals(entidades.createNativeQuery(sql).setParameter("id", id).getSingleResult());
    }

    boolean existe(Long id) { return perfis.findById(id).filter(Profissional::isAtivo).isPresent(); }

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
