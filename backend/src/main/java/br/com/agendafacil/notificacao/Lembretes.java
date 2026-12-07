package br.com.agendafacil.notificacao;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@EnableScheduling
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

    @Scheduled(fixedDelayString="PT15M")
    public void enviar() {
        var ids = db.queryForList("SELECT a.id FROM agendamento a WHERE " + ELEGIVEL + " ORDER BY a.inicio", Long.class);
        for (long id : ids) {
            try {
                transacao.executeWithoutResult(tx -> enviarSeElegivel(id));
            } catch (RuntimeException e) {
                log.warn("Falha ao enviar lembrete da reserva {} ({})", id, e.getClass().getSimpleName());
            }
        }
    }

    private void enviarSeElegivel(long id) {
        var mensagens = db.query("""
            SELECT u.email, a.nome_servico servico, t.nome profissional, a.inicio, a.fuso_reservado fuso
            FROM agendamento a JOIN usuario u ON u.id=a.cliente_id
            JOIN profissional p ON p.id=a.profissional_id JOIN usuario t ON t.id=p.usuario_id
            JOIN servico s ON s.id=a.servico_id WHERE a.id=? AND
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
            }, id);
        if (mensagens.isEmpty()) return;
        smtp.send(mensagens.getFirst());
        db.update("UPDATE agendamento SET lembrete_enviado=true WHERE id=?", id);
    }
}
