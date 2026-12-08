package br.com.agendafacil.agendamento.jdbc;

import br.com.agendafacil.agendamento.ReservaDtos.Grupo;
import br.com.agendafacil.agendamento.ReservaDtos.Movimento;
import br.com.agendafacil.agendamento.ReservaDtos.Reserva;
import br.com.agendafacil.agendamento.StatusReserva;
import br.com.agendafacil.usuario.Perfil;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ReservaJdbcRepository {
    private static final String TITULAR = """
        FROM agendamento a
        JOIN profissional p ON p.id = a.profissional_id
        JOIN servico s ON s.id = a.servico_id
        JOIN usuario titular ON titular.id = p.usuario_id
        JOIN usuario cliente ON cliente.id = a.cliente_id
        WHERE (a.cliente_id = ? OR p.usuario_id = ?)
        """;
    private static final String COLUNAS_RESERVA = """
        SELECT a.id, a.nome_servico, titular.nome AS profissional, cliente.nome AS cliente,
               a.fuso_reservado, a.inicio, a.fim, a.status, a.profissional_id, a.servico_id,
               a.preco_reservado, a.versao, p.fuso AS fuso_agenda,
               (p.ativo AND s.ativo AND a.fim - a.inicio = s.duracao_minutos * interval '1 minute') AS permite_troca,
               a.recebido_em IS NOT NULL AS recebido, a.nota
        """;
    private static final String ORIGEM_MOVIMENTOS = """
        FROM movimento m
        JOIN agendamento a ON a.id = m.reserva_id
        JOIN profissional p ON p.id = a.profissional_id
        """;
    private static final String PAGINACAO = " LIMIT ? OFFSET ?";

    public record Reagendamento(long profissional, long servico, Instant inicio, Instant fim,
                                StatusReserva status, long versao, ZoneId fuso) {}
    public record Cancelamento(Instant inicio, StatusReserva status, long versao) {}
    public record Conclusao(StatusReserva status, Instant fim) {}

    private final JdbcTemplate db;

    public ReservaJdbcRepository(JdbcTemplate db) {
        this.db = db;
    }

    public Optional<ZoneId> bloquearProfissional(long profissionalId) {
        // A gestão do catálogo usa o mesmo bloqueio no titular do perfil.
        return db.query("""
            SELECT p.fuso FROM profissional p JOIN usuario u ON u.id=p.usuario_id
            WHERE p.id=? FOR UPDATE OF u
            """, (rs, i) -> ZoneId.of(rs.getString(1)), profissionalId).stream().findFirst();
    }

    public OptionalLong inserir(long clienteId, long profissionalId, long servicoId, Instant inicio, Instant fim) {
        try {
            long id = db.queryForObject("""
                INSERT INTO agendamento(cliente_id,profissional_id,servico_id,inicio,fim,status)
                VALUES (?,?,?,?,?,'CONFIRMADO') RETURNING id
                """, Long.class, clienteId, profissionalId, servicoId, Timestamp.from(inicio), Timestamp.from(fim));
            return OptionalLong.of(id);
        } catch (DataIntegrityViolationException e) {
            if (sobreposicaoDeHorario(e)) return OptionalLong.empty();
            throw e;
        }
    }

    public Page<Reserva> listar(long id, Perfil perfil, Pageable pagina, Grupo grupo,
                                LocalDate data, String nome, String situacao, Duration prazo) {
        String ativa = "(a.status='CONFIRMADO' AND a.fim > now())";
        StringBuilder filtro = new StringBuilder(switch (grupo) {
            case TODAS -> "";
            case PROXIMAS -> " AND " + ativa;
            case HISTORICO -> " AND NOT " + ativa;
        });
        String ordem = grupo == Grupo.PROXIMAS ? "a.inicio, a.id" : "a.inicio DESC, a.id DESC";
        var argumentos = new ArrayList<Object>(List.of(id, id));
        if (data != null) {
            filtro.append(" AND (a.inicio AT TIME ZONE a.fuso_reservado)::date = ?");
            argumentos.add(data);
        }
        if (!situacao.isBlank() && !situacao.equals("TODAS")) {
            filtro.append(" AND a.status = ?");
            argumentos.add(situacao);
        }
        if (!nome.isBlank()) {
            filtro.append(perfil == Perfil.CLIENTE
                ? " AND strpos(lower(titular.nome), lower(?)) > 0"
                : " AND strpos(lower(cliente.nome), lower(?)) > 0");
            argumentos.add(nome.strip());
        }
        String origem = TITULAR + filtro;
        long total = db.queryForObject("SELECT count(*) " + origem, Long.class, argumentos.toArray());
        argumentos.add(pagina.getPageSize());
        argumentos.add(pagina.getOffset());
        var reservas = db.query(COLUNAS_RESERVA + origem + " ORDER BY " + ordem + PAGINACAO, (rs, i) -> {
                var inicio = rs.getTimestamp("inicio").toInstant();
                var cancelarAte = inicio.minus(prazo);
                return new Reserva(rs.getLong("id"), rs.getString("nome_servico"), rs.getString("profissional"),
                    rs.getString("cliente"), rs.getString("fuso_reservado"), inicio, rs.getTimestamp("fim").toInstant(),
                    StatusReserva.valueOf(rs.getString("status")), cancelarAte, !Instant.now().isAfter(cancelarAte),
                    rs.getLong("profissional_id"), rs.getLong("servico_id"), rs.getBigDecimal("preco_reservado"),
                    rs.getLong("versao"), rs.getString("fuso_agenda"), rs.getBoolean("permite_troca"),
                    rs.getBoolean("recebido"), perfil == Perfil.CLIENTE ? rs.getObject("nota", Integer.class) : null);
            }, argumentos.toArray());
        return new PageImpl<>(reservas, pagina, total);
    }

    public Page<Movimento> listarMovimentos(long usuarioId, Perfil perfil, Pageable pagina, Long reserva) {
        String origem = ORIGEM_MOVIMENTOS + (perfil == Perfil.PROFISSIONAL
            ? "WHERE p.usuario_id = ?"
            : "WHERE a.cliente_id = ? AND m.tipo NOT LIKE 'Recebimento%'");
        var args = new ArrayList<Object>();
        args.add(usuarioId);
        if (reserva != null) {
            origem += " AND a.id=?";
            args.add(reserva);
        }
        long total = db.queryForObject("SELECT count(*) " + origem, Long.class, args.toArray());
        args.add(pagina.getPageSize());
        args.add(pagina.getOffset());
        var itens = db.query("""
            SELECT m.id, m.tipo, a.nome_servico, m.momento, m.inicio, m.fuso, m.valor
            """ + origem + " ORDER BY m.id DESC" + PAGINACAO, (rs, i) ->
            new Movimento(rs.getLong("id"), rs.getString("tipo"), rs.getString("nome_servico"),
                rs.getTimestamp("momento").toInstant(), rs.getTimestamp("inicio").toInstant(),
                rs.getString("fuso"), rs.getBigDecimal("valor")), args.toArray());
        return new PageImpl<>(itens,pagina,total);
    }

    public Optional<Reagendamento> bloquearParaReagendar(long id, long clienteId) {
        // Mesma ordem de bloqueio usada na edição do catálogo e na criação de reservas.
        var titulares = db.query("""
            SELECT u.id FROM agendamento a JOIN profissional p ON p.id=a.profissional_id
            JOIN usuario u ON u.id=p.usuario_id WHERE a.id=? AND a.cliente_id=? FOR UPDATE OF u
            """, (rs, i) -> rs.getLong(1), id, clienteId);
        if (titulares.isEmpty()) return Optional.empty();
        return db.query("""
            SELECT a.profissional_id, a.servico_id, a.inicio, a.fim, a.status, a.versao, p.fuso
            FROM agendamento a JOIN profissional p ON p.id=a.profissional_id
            WHERE a.id=? AND a.cliente_id=? FOR UPDATE OF a
            """, (rs, i) -> new Reagendamento(rs.getLong(1), rs.getLong(2), rs.getTimestamp(3).toInstant(),
                rs.getTimestamp(4).toInstant(), StatusReserva.valueOf(rs.getString(5)), rs.getLong(6), ZoneId.of(rs.getString(7))),
            id, clienteId).stream().findFirst();
    }

    public boolean reagendar(long id, Instant inicio, Instant fim, ZoneId fuso) {
        try {
            db.update("""
                UPDATE agendamento SET inicio=?, fim=?, fuso_reservado=?, versao=versao+1, lembrete_enviado=false, lembrete_tentativa=null
                WHERE id=?
                """, Timestamp.from(inicio), Timestamp.from(fim), fuso.getId(), id);
            return true;
        } catch (DataIntegrityViolationException e) {
            if (sobreposicaoDeHorario(e)) return false;
            throw e;
        }
    }

    private static boolean sobreposicaoDeHorario(DataIntegrityViolationException e) {
        return e.getMostSpecificCause() instanceof SQLException sql && "23P01".equals(sql.getSQLState());
    }

    public Optional<Cancelamento> bloquearParaCancelar(long id, long usuarioId) {
        return db.query("SELECT a.inicio,a.status,a.versao " + TITULAR + " AND a.id=? FOR UPDATE OF a",
            (rs, i) -> new Cancelamento(rs.getTimestamp(1).toInstant(), StatusReserva.valueOf(rs.getString(2)), rs.getLong(3)),
            usuarioId, usuarioId, id).stream().findFirst();
    }

    public void cancelar(long id) {
        db.update("UPDATE agendamento SET status='CANCELADO', versao=versao+1 WHERE id=?", id);
    }

    public boolean registrarRecebimento(long id, long titularId, boolean recebido, long versao) {
        return db.update("""
            UPDATE agendamento a SET recebido_em=CASE WHEN ? THEN now() ELSE NULL END, versao=versao+1
            FROM profissional p WHERE a.profissional_id=p.id AND p.usuario_id=? AND a.id=? AND a.versao=?
            AND a.status='CONCLUIDO' AND a.preco_reservado IS NOT NULL AND (a.recebido_em IS NULL)=?
            """, recebido, titularId, id, versao, recebido) > 0;
    }

    public Optional<Conclusao> bloquearParaConcluir(long id, long titularId) {
        return db.query("""
            SELECT a.status,a.fim FROM agendamento a JOIN profissional p ON p.id=a.profissional_id
            WHERE a.id=? AND p.usuario_id=? FOR UPDATE OF a
            """, (rs, i) -> new Conclusao(StatusReserva.valueOf(rs.getString(1)), rs.getTimestamp(2).toInstant()),
            id, titularId).stream().findFirst();
    }

    public void concluir(long id) {
        db.update("UPDATE agendamento SET status='CONCLUIDO', versao=versao+1 WHERE id=?", id);
    }
}
