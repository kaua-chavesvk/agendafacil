package br.com.agendafacil.profissional;

import static br.com.agendafacil.profissional.CatalogoDtos.DadosBloqueio;
import static br.com.agendafacil.profissional.CatalogoDtos.Faixa;
import static br.com.agendafacil.profissional.CatalogoDtos.Pausa;
import static br.com.agendafacil.profissional.CatalogoDtos.Semana;
import static br.com.agendafacil.profissional.CatalogoService.ausente;
import static br.com.agendafacil.profissional.CatalogoService.invalido;
import br.com.agendafacil.disponibilidade.Bloqueio;
import br.com.agendafacil.disponibilidade.BloqueioRepository;
import br.com.agendafacil.disponibilidade.Disponibilidade;
import br.com.agendafacil.disponibilidade.DisponibilidadeRepository;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AgendaService {
    private final CatalogoService catalogo;
    private final DisponibilidadeRepository faixas;
    private final BloqueioRepository bloqueios;

    private final org.springframework.jdbc.core.JdbcTemplate db;

    public AgendaService(CatalogoService catalogo, DisponibilidadeRepository faixas, BloqueioRepository bloqueios,
                        org.springframework.jdbc.core.JdbcTemplate db) {
        this.db = db;
        this.catalogo = catalogo;
        this.faixas = faixas;
        this.bloqueios = bloqueios;
    }

    public Semana semana(Long usuarioId) {
        return new Semana(faixas.findByProfissionalIdOrderByDiaSemanaAscHoraInicioAsc(catalogo.perfilDoUsuario(usuarioId).getId())
            .stream().map(Faixa::de).toList());
    }

    @Transactional
    public Semana substituirSemana(Long usuarioId, Semana semana) {
        Long id = catalogo.perfilParaEdicao(usuarioId).getId();
        List<Faixa> ordenadas = semana.faixas().stream()
            .sorted(Comparator.comparing(Faixa::diaSemana).thenComparing(Faixa::horaInicio)).toList();
        Faixa anterior = null;
        for (Faixa faixa : ordenadas) {
            if ((!faixa.horaFim().equals(LocalTime.MIDNIGHT) && !faixa.horaInicio().isBefore(faixa.horaFim())) ||
                faixa.horaInicio().getSecond() != 0 || faixa.horaFim().getSecond() != 0 ||
                faixa.horaInicio().getNano() != 0 || faixa.horaFim().getNano() != 0) {
                throw invalido("Use horas e minutos, com término posterior ao início.");
            }
            if (anterior != null && anterior.diaSemana().equals(faixa.diaSemana()) &&
                (anterior.horaFim().equals(LocalTime.MIDNIGHT) || faixa.horaInicio().isBefore(anterior.horaFim()))) {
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
        return bloqueios.findByProfissionalId(catalogo.perfilDoUsuario(usuarioId).getId(),
            PageRequest.of(pagina.getPageNumber(), pagina.getPageSize(), Sort.by("inicio", "id"))).map(Pausa::de);
    }

    @Transactional
    public Pausa salvarBloqueio(Long usuarioId, Long id, DadosBloqueio dados) {
        Long profissionalId = catalogo.perfilParaEdicao(usuarioId).getId();
        if (!dados.inicio().isBefore(dados.fim())) throw invalido("O término deve ser posterior ao início.");
        Bloqueio bloqueio = id == null ? new Bloqueio(profissionalId)
            : bloqueios.findByIdAndProfissionalId(id, profissionalId).orElseThrow(() -> ausente("Bloqueio"));
        var conflitos = db.query("""
            SELECT id FROM agendamento WHERE profissional_id=? AND status='CONFIRMADO'
            AND inicio < ? AND fim > ? ORDER BY inicio, id LIMIT 1
            """, (rs,i) -> rs.getLong(1), profissionalId, java.sql.Timestamp.from(dados.fim()), java.sql.Timestamp.from(dados.inicio()));
        if (!conflitos.isEmpty()) throw new br.com.agendafacil.shared.exception.ApiException(
            org.springframework.http.HttpStatus.CONFLICT, new br.com.agendafacil.shared.exception.ErroApi(
                "BLOQUEIO_COM_RESERVA", "O período coincide com a reserva #" + conflitos.getFirst() + ". Consulte Minha agenda."));
        bloqueio.editar(dados.inicio(), dados.fim(), dados.motivo());
        return Pausa.de(bloqueios.save(bloqueio));
    }

    @Transactional
    public void excluirBloqueio(Long usuarioId, Long id) {
        Long profissionalId = catalogo.perfilParaEdicao(usuarioId).getId();
        bloqueios.delete(bloqueios.findByIdAndProfissionalId(id, profissionalId).orElseThrow(() -> ausente("Bloqueio")));
    }

}
