package br.com.agendafacil.agendamento;

import br.com.agendafacil.shared.exception.ApiException;
import br.com.agendafacil.shared.exception.ErroApi;
import br.com.agendafacil.usuario.Usuario;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AgendaProfissionalController {
    private final JdbcTemplate db;
    AgendaProfissionalController(JdbcTemplate db) { this.db = db; }
    record Evento(long id, String tipo, String titulo, String cliente, Instant inicio, Instant fim, String status) {}

    record Indicadores(String mes, String fuso, long abertos, long concluidos, long cancelados,
                       long semPreco, BigDecimal valorAberto, BigDecimal valorConcluido, BigDecimal recebido) {}

    @GetMapping("/api/profissionais/me/indicadores")
    Indicadores indicadores(@AuthenticationPrincipal Usuario usuario, @RequestParam(required = false) String mes) {
        var perfis = db.queryForList("SELECT fuso FROM profissional WHERE usuario_id=?", String.class, usuario.getId());
        if (perfis.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND,
            new ErroApi("SEM_PERFIL", "Cadastre seu perfil profissional para consultar os indicadores."));
        var zona = ZoneId.of(perfis.get(0));
        YearMonth periodo;
        try {
            periodo = mes == null ? YearMonth.now(zona) : YearMonth.parse(mes);
            if (periodo.getYear() < 1900 || periodo.getYear() > 9999) throw new DateTimeException("ano");
        } catch (DateTimeException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, new ErroApi("MES_INVALIDO", "Use o formato AAAA-MM."));
        }
        var de = Timestamp.from(periodo.atDay(1).atStartOfDay(zona).toInstant());
        var ate = Timestamp.from(periodo.plusMonths(1).atDay(1).atStartOfDay(zona).toInstant());
        return db.queryForObject("""
            SELECT count(*) FILTER (WHERE a.status='CONFIRMADO'),
                   count(*) FILTER (WHERE a.status='CONCLUIDO'),
                   count(*) FILTER (WHERE a.status='CANCELADO'),
                   count(*) FILTER (WHERE a.status<>'CANCELADO' AND a.preco_reservado IS NULL),
                   coalesce(sum(a.preco_reservado) FILTER (WHERE a.status='CONFIRMADO'), 0),
                   coalesce(sum(a.preco_reservado) FILTER (WHERE a.status='CONCLUIDO'), 0),
                   coalesce(sum(a.preco_reservado) FILTER (WHERE a.recebido_em IS NOT NULL), 0)
              FROM agendamento a JOIN profissional p ON p.id=a.profissional_id
             WHERE p.usuario_id=? AND a.inicio>=? AND a.inicio<?
            """, (rs, i) -> new Indicadores(periodo.toString(), zona.getId(), rs.getLong(1), rs.getLong(2),
                rs.getLong(3), rs.getLong(4), rs.getBigDecimal(5), rs.getBigDecimal(6), rs.getBigDecimal(7)), usuario.getId(), de, ate);
    }

    @GetMapping("/api/profissionais/me/agenda")
    List<Evento> agenda(@AuthenticationPrincipal Usuario usuario, @RequestParam Instant inicio, @RequestParam Instant fim) {
        if (!fim.isAfter(inicio) || Duration.between(inicio, fim).compareTo(Duration.ofDays(8)) > 0)
            throw new ApiException(HttpStatus.BAD_REQUEST, new ErroApi("INTERVALO_INVALIDO", "Consulte até uma semana por vez."));
        var de = Timestamp.from(inicio);
        var ate = Timestamp.from(fim);
        return db.query("""
            SELECT a.id, 'RESERVA' AS tipo, a.nome_servico, u.nome, a.inicio, a.fim, a.status
              FROM agendamento a JOIN profissional p ON p.id=a.profissional_id
              JOIN servico s ON s.id=a.servico_id JOIN usuario u ON u.id=a.cliente_id
             WHERE p.usuario_id=? AND a.status <> 'CANCELADO' AND a.inicio < ? AND a.fim > ?
            UNION ALL
            SELECT b.id, 'BLOQUEIO', b.motivo, '', b.inicio, b.fim, ''
              FROM bloqueio b JOIN profissional p ON p.id=b.profissional_id
             WHERE p.usuario_id=? AND b.inicio < ? AND b.fim > ?
             ORDER BY 5, 1
            """, (rs, i) -> new Evento(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getTimestamp(5).toInstant(), rs.getTimestamp(6).toInstant(), rs.getString(7)),
            usuario.getId(), ate, de, usuario.getId(), ate, de);
    }
}
