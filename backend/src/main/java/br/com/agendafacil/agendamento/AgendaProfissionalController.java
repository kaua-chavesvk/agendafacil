package br.com.agendafacil.agendamento;

import br.com.agendafacil.usuario.Usuario;
import br.com.agendafacil.shared.exception.*;
import java.sql.Timestamp;
import java.time.*;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class AgendaProfissionalController {
    private final JdbcTemplate db;
    AgendaProfissionalController(JdbcTemplate db) { this.db = db; }
    record Evento(long id, String tipo, String titulo, String cliente, Instant inicio, Instant fim, String status) {}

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
