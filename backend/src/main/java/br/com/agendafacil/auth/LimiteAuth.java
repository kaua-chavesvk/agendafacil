package br.com.agendafacil.auth;

import br.com.agendafacil.shared.exception.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class LimiteAuth {
    private final JdbcTemplate db;

    LimiteAuth(JdbcTemplate db) { this.db = db; }

    void consumir(String rota, String email, String origem) {
        db.update("DELETE FROM tentativa_auth WHERE janela <= now() - interval '15 minutes'");
        contar(rota + ":ip:" + origem, 100);
        contar(rota + ":email:" + email.toLowerCase(Locale.ROOT), 10);
    }

    private void contar(String chave, int maximo) {
        var id = UUID.nameUUIDFromBytes(chave.getBytes(StandardCharsets.UTF_8)).toString();
        var total = db.queryForObject("""
            INSERT INTO tentativa_auth (chave, janela, total) VALUES (?, now(), 1)
            ON CONFLICT (chave) DO UPDATE SET total = tentativa_auth.total + 1
            RETURNING total
            """, Integer.class, id);
        if (total > maximo) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
            new ErroApi("TENTATIVAS_EXCEDIDAS", "Muitas tentativas. Aguarde 15 minutos."));
    }
}
