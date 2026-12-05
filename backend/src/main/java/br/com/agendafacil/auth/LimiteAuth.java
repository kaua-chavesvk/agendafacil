package br.com.agendafacil.auth;

import br.com.agendafacil.shared.exception.ApiException;
import br.com.agendafacil.shared.exception.ErroApi;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class LimiteAuth {
    private final JdbcTemplate db;

    LimiteAuth(JdbcTemplate db) { this.db = db; }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public UUID consumir(String rota, String identidade, String origem) {
        db.update("DELETE FROM tentativa_auth_evento WHERE instante <= now() - interval '15 minutes'");
        var tentativa = UUID.randomUUID();
        registrar(tentativa, rota + ":ip:" + origem, 100);
        String escopo = rota.equals("login") ? origem + ":" : "";
        registrar(tentativa, rota + ":conta:" + escopo + identidade.toLowerCase(Locale.ROOT), 10);
        return tentativa;
    }

    void liberar(UUID tentativa) {
        db.update("DELETE FROM tentativa_auth_evento WHERE tentativa=?", tentativa);
    }

    private void registrar(UUID tentativa, String chave, int maximo) {
        var id = UUID.nameUUIDFromBytes(chave.getBytes(StandardCharsets.UTF_8));
        db.query("SELECT pg_advisory_xact_lock(?)", rs -> {}, id.getMostSignificantBits());
        Integer espera = db.queryForObject("""
            SELECT CASE WHEN count(*) >= ? THEN GREATEST(1,
                ceil(extract(epoch FROM min(instante) + interval '15 minutes' - now()))::int)
                ELSE 0 END FROM tentativa_auth_evento
            WHERE chave=? AND instante > now() - interval '15 minutes'
            """, Integer.class, maximo, id);
        if (espera > 0) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
            new ErroApi("TENTATIVAS_EXCEDIDAS", "Muitas tentativas. Tente novamente mais tarde."), espera);
        db.update("INSERT INTO tentativa_auth_evento(tentativa,chave) VALUES (?,?)", tentativa, id);
    }
}
