package br.com.agendafacil.agendamento;

import br.com.agendafacil.shared.exception.*;
import br.com.agendafacil.usuario.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.sql.Timestamp;
import java.time.*;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/agendamentos")
public class ReservasController {
    record Pedido(@NotNull @Positive Long profissionalId, @NotNull @Positive Long servicoId, @NotNull Instant inicio) {}
    record Reserva(long id, String servico, String profissional, String cliente, String fuso,
                   Instant inicio, Instant fim, String status, Instant cancelarAte, boolean dentroDoPrazo,
                   long profissionalId, long servicoId, java.math.BigDecimal preco, long versao,
                   String fusoAgenda, boolean podeReagendar, boolean recebido, Integer nota) {}

    private final ConsultaHorarios horarios;
    private final JdbcTemplate db;
    private final Duration prazo;

    public ReservasController(ConsultaHorarios horarios, JdbcTemplate db,
            @Value("${app.cancelamento-antecedencia}") Duration prazo) {
        if (prazo.isNegative()) throw new IllegalArgumentException("Antecedência negativa");
        this.horarios = horarios;
        this.db = db;
        this.prazo = prazo;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public java.util.Map<String, Long> reservar(@AuthenticationPrincipal Usuario usuario, @Valid @RequestBody Pedido pedido) {
        if (usuario.getPerfil() != Perfil.CLIENTE)
            throw erro(HttpStatus.FORBIDDEN, "PERFIL_INVALIDO", "Apenas clientes podem reservar.");
        // A gestão do catálogo usa o mesmo bloqueio no titular do perfil.
        var fusos = db.query("""
            SELECT p.fuso FROM profissional p JOIN usuario u ON u.id=p.usuario_id
            WHERE p.id=? FOR UPDATE OF u
            """, (rs, i) -> ZoneId.of(rs.getString(1)), pedido.profissionalId());
        if (fusos.isEmpty()) throw ausente();
        var data = pedido.inicio().atZone(fusos.getFirst()).toLocalDate();
        var slot = horarios.listar(pedido.profissionalId(), pedido.servicoId(), data).stream()
            .filter(h -> h.inicio().equals(pedido.inicio())).findFirst().orElseThrow(ReservasController::ocupado);
        try {
            var id = db.queryForObject("""
                INSERT INTO agendamento(cliente_id,profissional_id,servico_id,inicio,fim,status)
                VALUES (?,?,?,?,?,'CONFIRMADO') RETURNING id
                """, Long.class, usuario.getId(), pedido.profissionalId(), pedido.servicoId(),
                Timestamp.from(slot.inicio()), Timestamp.from(slot.fim()));
            return java.util.Map.of("id", id);
        } catch (DataIntegrityViolationException e) {
            if (e.getMostSpecificCause() instanceof java.sql.SQLException sql && "23P01".equals(sql.getSQLState()))
                throw ocupado();
            throw e;
        }
    }

    private static final String TITULAR = """
        FROM agendamento a JOIN profissional p ON p.id=a.profissional_id
        JOIN servico s ON s.id=a.servico_id JOIN usuario titular ON titular.id=p.usuario_id
        JOIN usuario cliente ON cliente.id=a.cliente_id WHERE (a.cliente_id=? OR p.usuario_id=?)
        """;

    enum Grupo { TODAS, PROXIMAS, HISTORICO }

    @GetMapping("/meus")
    @Transactional(readOnly = true)
    public Page<Reserva> meus(@AuthenticationPrincipal Usuario usuario, Pageable pagina,
                              @RequestParam(defaultValue = "TODAS") Grupo grupo,
                              @RequestParam(required=false) LocalDate data,
                              @RequestParam(defaultValue="") String nome,
                              @RequestParam(defaultValue="") String situacao) {
        String ativa = "(a.status IN ('PENDENTE','CONFIRMADO') AND a.fim > now())";
        String filtro = switch (grupo) {
            case TODAS -> "";
            case PROXIMAS -> " AND " + ativa;
            case HISTORICO -> " AND NOT " + ativa;
        };
        String ordem = grupo == Grupo.PROXIMAS ? "a.inicio, a.id" : "a.inicio DESC, a.id DESC";
        long id = usuario.getId();
        var argumentos = new java.util.ArrayList<Object>(List.of(id, id));
        if (data != null) {
            filtro += " AND (a.inicio AT TIME ZONE a.fuso_reservado)::date=?";
            argumentos.add(data);
        }
        if (!situacao.isBlank() && !situacao.equals("TODAS")) {
            filtro += " AND a.status=?";
            argumentos.add(situacao);
        }
        if (!nome.isBlank()) {
            String coluna = usuario.getPerfil()==Perfil.CLIENTE ? "titular.nome" : "cliente.nome";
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
                return new Reserva(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                    inicio, rs.getTimestamp(7).toInstant(), rs.getString(8), inicio.minus(prazo), !Instant.now().isAfter(inicio.minus(prazo)),
                    rs.getLong(9), rs.getLong(10), rs.getBigDecimal(11), rs.getLong(12), rs.getString(13), rs.getBoolean(14), rs.getBoolean(15),
                    usuario.getPerfil()==Perfil.CLIENTE ? rs.getObject(16,Integer.class) : null);
            }, argumentos.toArray());
        return new PageImpl<>(reservas, pagina, total);
    }

    record Movimento(long id, String tipo, String servico, Instant momento, Instant inicio, String fuso,
                     java.math.BigDecimal valor) {}

    @GetMapping("/avisos")
    public Page<Movimento> avisos(@AuthenticationPrincipal Usuario usuario, Pageable pagina,
                                  @RequestParam(required=false) Long reserva) {
        boolean profissional = usuario.getPerfil()==Perfil.PROFISSIONAL;
        String origem = """
            FROM movimento m JOIN agendamento a ON a.id=m.reserva_id
            JOIN profissional p ON p.id=a.profissional_id WHERE
            """ + (profissional ? "p.usuario_id=?" : "a.cliente_id=? AND m.tipo NOT LIKE 'Recebimento%'");
        var args = new java.util.ArrayList<Object>();
        args.add(usuario.getId());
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

    public record Mudanca(@NotNull Instant inicio, @NotNull @PositiveOrZero Long versao) {}

    @PatchMapping("/{id}/reagendar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void reagendar(@AuthenticationPrincipal Usuario usuario, @PathVariable long id,
                          @Valid @RequestBody Mudanca pedido) {
        if (usuario.getPerfil() != Perfil.CLIENTE)
            throw erro(HttpStatus.FORBIDDEN, "PERFIL_INVALIDO", "Apenas o cliente pode reagendar.");
        // Mesma ordem de bloqueio usada na edição do catálogo e na criação de reservas.
        var titulares = db.query("""
            SELECT u.id FROM agendamento a JOIN profissional p ON p.id=a.profissional_id
            JOIN usuario u ON u.id=p.usuario_id WHERE a.id=? AND a.cliente_id=? FOR UPDATE OF u
            """, (rs,i) -> rs.getLong(1), id, usuario.getId());
        if (titulares.isEmpty()) throw ausente();
        record Atual(long profissional, long servico, Instant inicio, Instant fim, String status, long versao, ZoneId fuso) {}
        var atual = db.queryForObject("""
            SELECT a.profissional_id, a.servico_id, a.inicio, a.fim, a.status, a.versao, p.fuso
            FROM agendamento a JOIN profissional p ON p.id=a.profissional_id
            WHERE a.id=? AND a.cliente_id=? FOR UPDATE OF a
            """, (rs,i) -> new Atual(rs.getLong(1), rs.getLong(2), rs.getTimestamp(3).toInstant(),
                rs.getTimestamp(4).toInstant(), rs.getString(5), rs.getLong(6), ZoneId.of(rs.getString(7))),
            id, usuario.getId());
        if (atual.versao()!=pedido.versao() || !atual.status().equals("CONFIRMADO"))
            throw erro(HttpStatus.CONFLICT, "RESERVA_ALTERADA", "A reserva mudou. Atualize a lista.");
        if (Instant.now().isAfter(atual.inicio().minus(prazo)))
            throw erro(HttpStatus.CONFLICT, "PRAZO_ENCERRADO", "O prazo de reagendamento terminou.");
        var data = pedido.inicio().atZone(atual.fuso()).toLocalDate();
        var slot = horarios.listar(atual.profissional(), atual.servico(), data).stream()
            .filter(h -> h.inicio().equals(pedido.inicio())).findFirst().orElseThrow(ReservasController::ocupado);
        if (!Duration.between(slot.inicio(), slot.fim()).equals(Duration.between(atual.inicio(), atual.fim())))
            throw erro(HttpStatus.CONFLICT, "DURACAO_ALTERADA", "A duração do serviço mudou. Consulte o profissional.");
        try {
            db.update("""
                UPDATE agendamento SET inicio=?, fim=?, fuso_reservado=?, versao=versao+1, lembrete_enviado=false, lembrete_tentativa=null
                WHERE id=?
                """, Timestamp.from(slot.inicio()), Timestamp.from(slot.fim()), atual.fuso().getId(), id);
        } catch (DataIntegrityViolationException e) {
            if (e.getMostSpecificCause() instanceof java.sql.SQLException sql && "23P01".equals(sql.getSQLState()))
                throw ocupado();
            throw e;
        }
    }

    @PatchMapping("/{id}/cancelar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void cancelar(@AuthenticationPrincipal Usuario usuario, @PathVariable long id, @RequestParam(required=false) Long versao) {
        if (versao == null) throw erro(HttpStatus.CONFLICT, "RESERVA_ALTERADA", "Atualize a página e confira o horário antes de cancelar.");
        record Estado(Instant inicio, String status, long versao) {}
        List<Estado> atual = db.query("SELECT a.inicio,a.status,a.versao " + TITULAR + " AND a.id=? FOR UPDATE OF a",
            (rs, i) -> new Estado(rs.getTimestamp(1).toInstant(), rs.getString(2), rs.getLong(3)), usuario.getId(), usuario.getId(), id);
        if (atual.isEmpty()) throw ausente();
        var reserva = atual.getFirst();
        if (reserva.status().equals("CANCELADO")) return;
        if (reserva.versao() != versao)
            throw erro(HttpStatus.CONFLICT, "RESERVA_ALTERADA", "A reserva mudou. Atualize a página e confira o horário.");
        if (reserva.status().equals("CONCLUIDO") || Instant.now().isAfter(reserva.inicio().minus(prazo)))
            throw erro(HttpStatus.CONFLICT, "CANCELAMENTO_INDISPONIVEL", "O prazo de cancelamento terminou.");
        db.update("UPDATE agendamento SET status='CANCELADO', versao=versao+1 WHERE id=?", id);
    }

    @PatchMapping("/{id}/recebimento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void receber(@AuthenticationPrincipal Usuario usuario, @PathVariable long id,
                        @RequestParam boolean recebido, @RequestParam long versao) {
        if (usuario.getPerfil() != Perfil.PROFISSIONAL)
            throw erro(HttpStatus.FORBIDDEN, "PERFIL_INVALIDO", "Apenas profissionais podem registrar recebimentos.");
        int alteradas = db.update("""
            UPDATE agendamento a SET recebido_em=CASE WHEN ? THEN now() ELSE NULL END, versao=versao+1
            FROM profissional p WHERE a.profissional_id=p.id AND p.usuario_id=? AND a.id=? AND a.versao=?
            AND a.status='CONCLUIDO' AND a.preco_reservado IS NOT NULL AND (a.recebido_em IS NULL)=?
            """, recebido, usuario.getId(), id, versao, recebido);
        if (alteradas == 0) throw erro(HttpStatus.CONFLICT, "RECEBIMENTO_INVALIDO",
            "Confira se o atendimento foi concluído e atualize a lista antes de tentar novamente.");
    }

    @PatchMapping("/{id}/concluir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void concluir(@AuthenticationPrincipal Usuario usuario, @PathVariable long id) {
        if (usuario.getPerfil() != Perfil.PROFISSIONAL)
            throw erro(HttpStatus.FORBIDDEN, "PERFIL_INVALIDO", "Somente o profissional pode concluir o atendimento.");
        record Estado(String status, Instant fim) {}
        var estados = db.query("""
            SELECT a.status,a.fim FROM agendamento a JOIN profissional p ON p.id=a.profissional_id
            WHERE a.id=? AND p.usuario_id=? FOR UPDATE OF a
            """, (rs,i) -> new Estado(rs.getString(1), rs.getTimestamp(2).toInstant()), id, usuario.getId());
        if (estados.isEmpty()) throw ausente();
        var estado = estados.getFirst();
        if (estado.status().equals("CONCLUIDO")) return;
        if (!estado.status().equals("CONFIRMADO") || estado.fim().isAfter(Instant.now()))
            throw erro(HttpStatus.CONFLICT, "CONCLUSAO_INDISPONIVEL", "Só é possível concluir uma reserva confirmada após o término.");
        db.update("UPDATE agendamento SET status='CONCLUIDO', versao=versao+1 WHERE id=?", id);
    }

    private static ApiException ocupado() {
        return erro(HttpStatus.CONFLICT, "HORARIO_INDISPONIVEL", "Este horário já não está disponível. Escolha outro.");
    }

    private static ApiException ausente() {
        return erro(HttpStatus.NOT_FOUND, "NAO_ENCONTRADO", "Registro não encontrado.");
    }

    private static ApiException erro(HttpStatus status, String codigo, String mensagem) {
        return new ApiException(status, new ErroApi(codigo, mensagem));
    }
}
