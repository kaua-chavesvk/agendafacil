package br.com.agendafacil.agendamento.jdbc;

import br.com.agendafacil.agendamento.ReservaDtos.Grupo;
import br.com.agendafacil.agendamento.ReservaDtos.Movimento;
import br.com.agendafacil.agendamento.ReservaDtos.Reserva;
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
        FROM agendamento a JOIN profissional p ON p.id=a.profissional_id
        JOIN servico s ON s.id=a.servico_id JOIN usuario titular ON titular.id=p.usuario_id
        JOIN usuario cliente ON cliente.id=a.cliente_id WHERE (a.cliente_id=? OR p.usuario_id=?)
        """;

    public record Reagendamento(long profissional, long servico, Instant inicio, Instant fim,
                                String status, long versao, ZoneId fuso) {}
    public record Cancelamento(Instant inicio, String status, long versao) {}
    public record Conclusao(String status, Instant fim) {}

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
        String ativa = "(a.status IN ('PENDENTE','CONFIRMADO') AND a.fim > now())";
        String filtro = switch (grupo) {
            case TODAS -> "";
            case PROXIMAS -> " AND " + ativa;
            case HISTORICO -> " AND NOT " + ativa;
        };
        String ordem = grupo == Grupo.PROXIMAS ? "a.inicio, a.id" : "a.inicio DESC, a.id DESC";
        var argumentos = new ArrayList<Object>(List.of(id, id));
        if (data != null) {
            filtro += " AND (a.inicio AT TIME ZONE a.fuso_reservado)::date=?";
            argumentos.add(data);
        }
        if (!situacao.isBlank() && !situacao.equals("TODAS")) {
            filtro += " AND a.status=?";
            argumentos.add(situacao);
        }
        if (!nome.isBlank()) {
            String coluna = perfil == Perfil.CLIENTE ? "titular.nome" : "cliente.nome";
            filtro += " AND strpos(lower(" + coluna + "),lower(?))>0";
            argumentos.add(nome.strip());
        }
        long total = db.queryForObject("SELECT count(*) " + TITULAR + filtro, Long.class, argumentos.toArray());
        argumentos.add(pagina.getPageSize());
        argumentos.add(pagina.getOffset());
        var reservas = db.query("SELECT a.id, a.nome_servico, titular.nome, cliente.nome, a.fuso_reservado, a.inicio, a.fim, a.status, "
            + "a.profissional_id, a.servico_id, a.preco_reservado, a.versao, p.fuso, "
            + "(p.ativo AND s.ativo AND a.fim-a.inicio=s.duracao_minutos * interval '1 minute'), a.recebido_em IS NOT NULL, a.nota "
            + TITULAR + filtro + " ORDER BY " + ordem + " LIMIT ? OFFSET ?", (rs, i) -> {
                var inicio = rs.getTimestamp(6).toInstant();
                var cancelarAte = inicio.minus(prazo);
                return new Reserva(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                    inicio, rs.getTimestamp(7).toInstant(), rs.getString(8), cancelarAte, !Instant.now().isAfter(cancelarAte),
                    rs.getLong(9), rs.getLong(10), rs.getBigDecimal(11), rs.getLong(12), rs.getString(13), rs.getBoolean(14), rs.getBoolean(15),
                    perfil == Perfil.CLIENTE ? rs.getObject(16,Integer.class) : null);
            }, argumentos.toArray());
        return new PageImpl<>(reservas, pagina, total);
    }

    public Page<Movimento> listarMovimentos(long usuarioId, Perfil perfil, Pageable pagina, Long reserva) {
        boolean profissional = perfil == Perfil.PROFISSIONAL;
        String origem = """
            FROM movimento m JOIN agendamento a ON a.id=m.reserva_id
            JOIN profissional p ON p.id=a.profissional_id WHERE
            """ + (profissional ? "p.usuario_id=?" : "a.cliente_id=? AND m.tipo NOT LIKE 'Recebimento%'");
        var args = new ArrayList<Object>();
        args.add(usuarioId);
        if (reserva != null) {
            origem += " AND a.id=?";
            args.add(reserva);
        }
        long total = db.queryForObject("SELECT count(*) " + origem, Long.class, args.toArray());
        args.add(pagina.getPageSize());
        args.add(pagina.getOffset());
        var itens = db.query("SELECT m.id,m.tipo,a.nome_servico,m.momento,m.inicio,m.fuso,m.valor "
            + origem + " ORDER BY m.id DESC LIMIT ? OFFSET ?", (rs,i) ->
            new Movimento(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getTimestamp(4).toInstant(),
                rs.getTimestamp(5).toInstant(),rs.getString(6),rs.getBigDecimal(7)),args.toArray());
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
                rs.getTimestamp(4).toInstant(), rs.getString(5), rs.getLong(6), ZoneId.of(rs.getString(7))),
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
            (rs, i) -> new Cancelamento(rs.getTimestamp(1).toInstant(), rs.getString(2), rs.getLong(3)),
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
            """, (rs, i) -> new Conclusao(rs.getString(1), rs.getTimestamp(2).toInstant()),
            id, titularId).stream().findFirst();
    }

    public void concluir(long id) {
        db.update("UPDATE agendamento SET status='CONCLUIDO', versao=versao+1 WHERE id=?", id);
    }
}
