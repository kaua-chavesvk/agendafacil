package br.com.agendafacil.notificacao;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import org.springframework.mail.MailAuthenticationException;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component

@ConditionalOnProperty(name="app.lembretes.ativos", havingValue="true")
public class Lembretes {
    private static final Logger log = LoggerFactory.getLogger(Lembretes.class);
    private static final String ELEGIVEL = """
        a.status='CONFIRMADO' AND NOT a.lembrete_enviado
        AND EXISTS (SELECT 1 FROM usuario verificado WHERE verificado.id=a.cliente_id AND verificado.email_verificado)
        AND a.inicio > now() AND a.inicio <= now() + interval '24 hours'
        """;
    private final JdbcTemplate db;
    private final JavaMailSender smtp;
    private final TransactionTemplate transacao;
    private final String remetente;

    public Lembretes(JdbcTemplate db, JavaMailSender smtp, TransactionTemplate transacao,
                     @Value("${app.lembretes.remetente}") String remetente) {
        this.db = db; this.smtp = smtp; this.transacao = transacao; this.remetente = remetente;
    }


    public record Resultado(int enviados, int falhas, long pendentesDeConferencia) {}

    public Resultado enviar() {
        int enviados = 0;
        int falhas = 0;
        var ids = db.queryForList("SELECT a.id FROM agendamento a WHERE " + ELEGIVEL + " AND a.lembrete_tentativa IS NULL ORDER BY a.inicio LIMIT 100", Long.class);
        for (long id : ids) {
            UUID tentativa = UUID.randomUUID();
            try {
                // Persistir antes do SMTP impede reenvio automático se o commit posterior falhar.
                int reservado = db.update("UPDATE agendamento a SET lembrete_tentativa=? WHERE a.id=? "
                    + "AND a.lembrete_tentativa IS NULL AND " + ELEGIVEL, tentativa, id);
                if (reservado == 0) continue;
                if (Boolean.TRUE.equals(transacao.execute(tx -> enviarSeElegivel(id, tentativa)))) enviados++;
            } catch (MailAuthenticationException e) {
                db.update("UPDATE agendamento SET lembrete_tentativa=NULL WHERE id=? AND lembrete_tentativa=?", id, tentativa);
                falhas++;
                log.warn("Autenticação SMTP recusada");
                break;
            } catch (RuntimeException e) {
                falhas++;
                log.warn("Falha ao enviar lembrete da reserva {} ({})", id, e.getClass().getSimpleName());
            }
        }
        long pendentes = db.queryForObject("SELECT count(*) FROM agendamento a WHERE "
            + ELEGIVEL + " AND a.lembrete_tentativa IS NOT NULL", Long.class);
        return new Resultado(enviados, falhas, pendentes);
    }

    private boolean enviarSeElegivel(long id, UUID tentativa) {
        var mensagens = db.query("""
            SELECT u.email, a.nome_servico servico, t.nome profissional, a.inicio, a.fuso_reservado fuso
            FROM agendamento a JOIN usuario u ON u.id=a.cliente_id
            JOIN profissional p ON p.id=a.profissional_id JOIN usuario t ON t.id=p.usuario_id
            JOIN servico s ON s.id=a.servico_id WHERE a.id=? AND a.lembrete_tentativa=? AND
            """ + ELEGIVEL + " FOR UPDATE OF a SKIP LOCKED", (rs, i) -> {
                var fuso = ZoneId.of(rs.getString("fuso"));
                var data = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm", Locale.forLanguageTag("pt-BR"))
                    .withZone(fuso).format(rs.getTimestamp("inicio").toInstant());
                var msg = new SimpleMailMessage();
                msg.setFrom(remetente);
                msg.setTo(rs.getString("email"));
                msg.setSubject("Lembrete do seu atendimento no AgendaFácil");
                msg.setText("%s com %s em %s (%s).".formatted(rs.getString("servico"), rs.getString("profissional"), data, fuso));
                return msg;
            }, id, tentativa);
        if (mensagens.isEmpty()) return false;
        smtp.send(mensagens.getFirst());
        db.update("UPDATE agendamento SET lembrete_enviado=true, lembrete_tentativa=NULL WHERE id=?", id);
        return true;
    }
}
