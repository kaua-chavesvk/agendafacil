package br.com.agendafacil.agendamento;

import br.com.agendafacil.disponibilidade.DisponibilidadeRepository;
import br.com.agendafacil.profissional.ProfissionalRepository;
import br.com.agendafacil.servico.ServicoRepository;
import br.com.agendafacil.shared.exception.ApiException;
import br.com.agendafacil.shared.exception.ErroApi;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@org.springframework.stereotype.Service
@Transactional(readOnly = true)
public class ConsultaHorarios {
    private final ProfissionalRepository profissionais;
    private final ServicoRepository servicos;
    private final DisponibilidadeRepository semana;
    private final JdbcTemplate db;

    public ConsultaHorarios(ProfissionalRepository profissionais, ServicoRepository servicos,
            DisponibilidadeRepository semana, JdbcTemplate db) {
        this.profissionais = profissionais;
        this.servicos = servicos;
        this.semana = semana;
        this.db = db;
    }

    List<HorariosLivres.Intervalo> listar(Long id, Long servicoId, LocalDate data) {
        var perfil = profissionais.findById(id).filter(p -> p.isAtivo()).orElseThrow(() -> ausente("Profissional"));
        var servico = servicos.findByIdAndProfissionalId(servicoId, id).filter(s -> s.isAtivo()).orElseThrow(() -> ausente("Serviço"));
        var fuso = ZoneId.of(perfil.getFuso());
        Instant agora = Instant.now();
        if (data.isBefore(agora.atZone(fuso).toLocalDate())) return List.of();
        var faixas = semana.findByProfissionalIdOrderByDiaSemanaAscHoraInicioAsc(id).stream()
            .filter(f -> f.getDiaSemana() == data.getDayOfWeek().getValue())
            .map(f -> new HorariosLivres.Expediente(f.getHoraInicio(), f.getHoraFim())).toList();
        if (faixas.isEmpty()) return List.of();
        var inicio = Timestamp.from(data.atStartOfDay(fuso).toInstant());
        var fim = Timestamp.from(data.plusDays(1).atStartOfDay(fuso).toInstant());
        var ocupados = db.query("""
            SELECT inicio, fim FROM bloqueio WHERE profissional_id = ? AND inicio < ? AND fim > ?
            UNION ALL
            SELECT inicio, fim FROM agendamento WHERE profissional_id = ? AND status <> 'CANCELADO'
                AND tstzrange(inicio, fim, '[)') && tstzrange(?, ?, '[)')
            ORDER BY inicio
            """, (rs, i) -> new HorariosLivres.Intervalo(rs.getTimestamp(1).toInstant(), rs.getTimestamp(2).toInstant()),
            id, fim, inicio, id, inicio, fim);
        return HorariosLivres.calcular(data, fuso, servico.getDuracaoMinutos(), faixas, ocupados, agora);
    }

    private static ApiException ausente(String tipo) {
        return new ApiException(HttpStatus.NOT_FOUND, new ErroApi("NAO_ENCONTRADO", tipo + " não encontrado."));
    }
}
