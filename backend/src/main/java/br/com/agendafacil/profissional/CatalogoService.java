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

@Service
@Transactional(readOnly = true)
public class CatalogoService {
    private final ProfissionalRepository perfis;
    private final ServicoRepository servicos;
    private final DisponibilidadeRepository faixas;
    private final BloqueioRepository bloqueios;
    private final EntityManager entidades;

    public CatalogoService(ProfissionalRepository perfis, ServicoRepository servicos,
        DisponibilidadeRepository faixas, BloqueioRepository bloqueios, EntityManager entidades) {
        this.perfis = perfis;
        this.servicos = servicos;
        this.faixas = faixas;
        this.bloqueios = bloqueios;
        this.entidades = entidades;
    }

    public Page<Perfil> listar(Pageable pagina) {
        return perfis.findAllBy(ordenarPorId(pagina)).map(Perfil::de);
    }

    public Perfil consultar(Long id) {
        return Perfil.de(perfis.findById(id).orElseThrow(() -> ausente("Perfil")));
    }

    public Optional<Perfil> meuPerfil(Long usuarioId) {
        return perfis.findByUsuarioId(usuarioId).map(Perfil::de);
    }

    @Transactional
    public Perfil salvarPerfil(Long usuarioId, DadosPerfil dados) {
        Usuario titular = bloquearTitular(usuarioId);
        Profissional perfil = perfis.findByUsuarioId(usuarioId).orElseGet(() -> new Profissional(titular));
        perfil.editar(dados.especialidade(), dados.bio());
        return Perfil.de(perfis.save(perfil));
    }

    @Transactional
    public void excluirPerfil(Long usuarioId) {
        perfis.delete(perfilParaEdicao(usuarioId));
    }

    public Page<Oferta> listarServicos(Long profissionalId, Pageable pagina) {
        if (!perfis.existsById(profissionalId)) throw ausente("Perfil");
        return servicos.findByProfissionalId(profissionalId, ordenarPorId(pagina)).map(Oferta::de);
    }

    @Transactional
    public Oferta salvarServico(Long usuarioId, Long id, DadosServico dados) {
        Long profissionalId = perfilParaEdicao(usuarioId).getId();
        Servico servico = id == null ? new Servico(profissionalId)
            : servicos.findByIdAndProfissionalId(id, profissionalId).orElseThrow(() -> ausente("Serviço"));
        servico.editar(dados.nome(), dados.duracaoMinutos(), dados.preco());
        return Oferta.de(servicos.save(servico));
    }

    @Transactional
    public void excluirServico(Long usuarioId, Long id) {
        Long profissionalId = perfilParaEdicao(usuarioId).getId();
        servicos.delete(servicos.findByIdAndProfissionalId(id, profissionalId).orElseThrow(() -> ausente("Serviço")));
    }

    public Semana semana(Long usuarioId) {
        return new Semana(faixas.findByProfissionalIdOrderByDiaSemanaAscHoraInicioAsc(perfilDoUsuario(usuarioId).getId())
            .stream().map(Faixa::de).toList());
    }

    @Transactional
    public Semana substituirSemana(Long usuarioId, Semana semana) {
        Long id = perfilParaEdicao(usuarioId).getId();
        List<Faixa> ordenadas = semana.faixas().stream()
            .sorted(Comparator.comparing(Faixa::diaSemana).thenComparing(Faixa::horaInicio)).toList();
        Faixa anterior = null;
        for (Faixa faixa : ordenadas) {
            if (!faixa.horaInicio().isBefore(faixa.horaFim()) ||
                faixa.horaInicio().getSecond() != 0 || faixa.horaFim().getSecond() != 0 ||
                faixa.horaInicio().getNano() != 0 || faixa.horaFim().getNano() != 0) {
                throw invalido("Use horas e minutos, com término posterior ao início.");
            }
            if (anterior != null && anterior.diaSemana().equals(faixa.diaSemana()) &&
                faixa.horaInicio().isBefore(anterior.horaFim())) {
                throw invalido("Dois períodos se sobrepõem no mesmo dia.");
            }
            anterior = faixa;
        }
        faixas.deleteByProfissionalId(id);
        for (Faixa faixa : ordenadas) {
            Disponibilidade d = new Disponibilidade(id);
            d.editar(faixa.diaSemana(), faixa.horaInicio(), faixa.horaFim());
            faixas.save(d);
        }
        return new Semana(ordenadas);
    }

    public Page<Pausa> meusBloqueios(Long usuarioId, Pageable pagina) {
        return bloqueios.findByProfissionalId(perfilDoUsuario(usuarioId).getId(),
            PageRequest.of(pagina.getPageNumber(), pagina.getPageSize(), Sort.by("inicio", "id"))).map(Pausa::de);
    }

    @Transactional
    public Pausa salvarBloqueio(Long usuarioId, Long id, DadosBloqueio dados) {
        Long profissionalId = perfilParaEdicao(usuarioId).getId();
        if (!dados.inicio().isBefore(dados.fim())) throw invalido("O término deve ser posterior ao início.");
        Bloqueio bloqueio = id == null ? new Bloqueio(profissionalId)
            : bloqueios.findByIdAndProfissionalId(id, profissionalId).orElseThrow(() -> ausente("Bloqueio"));
        bloqueio.editar(dados.inicio(), dados.fim(), dados.motivo());
        return Pausa.de(bloqueios.save(bloqueio));
    }

    @Transactional
    public void excluirBloqueio(Long usuarioId, Long id) {
        Long profissionalId = perfilParaEdicao(usuarioId).getId();
        bloqueios.delete(bloqueios.findByIdAndProfissionalId(id, profissionalId).orElseThrow(() -> ausente("Bloqueio")));
    }

    private Usuario bloquearTitular(Long usuarioId) {
        return entidades.find(Usuario.class, usuarioId, LockModeType.PESSIMISTIC_WRITE);
    }

    private Profissional perfilParaEdicao(Long usuarioId) {
        bloquearTitular(usuarioId);
        return perfilDoUsuario(usuarioId);
    }

    private Profissional perfilDoUsuario(Long usuarioId) {
        return perfis.findByUsuarioId(usuarioId).orElseThrow(() -> ausente("Perfil"));
    }

    private static Pageable ordenarPorId(Pageable pagina) {
        return PageRequest.of(pagina.getPageNumber(), pagina.getPageSize(), Sort.by("id"));
    }

    private static ApiException ausente(String recurso) {
        return new ApiException(HttpStatus.NOT_FOUND, new ErroApi("NAO_ENCONTRADO", recurso + " não encontrado."));
    }

    private static ApiException invalido(String mensagem) {
        return new ApiException(HttpStatus.BAD_REQUEST, new ErroApi("INTERVALO_INVALIDO", mensagem));
    }
}
