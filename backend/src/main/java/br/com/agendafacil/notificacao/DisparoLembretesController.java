package br.com.agendafacil.notificacao;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
class DisparoLembretesController {
    private final String segredo;
    private final ObjectProvider<Lembretes> lembretes;

    DisparoLembretesController(@Value("${LEMBRETES_CHAVE:}") String segredo, ObjectProvider<Lembretes> lembretes) {
        this.segredo = segredo;
        this.lembretes = lembretes;
    }

    @PostMapping("/api/interno/lembretes")
    ResponseEntity<Lembretes.Resultado> disparar(@RequestHeader(value="Authorization", defaultValue="") String cabecalho) {
        if (segredo.isBlank() || !MessageDigest.isEqual(("Bearer " + segredo).getBytes(StandardCharsets.UTF_8),
                cabecalho.getBytes(StandardCharsets.UTF_8))) return ResponseEntity.status(401).build();
        var servico = lembretes.getIfAvailable();
        if (servico == null) return ResponseEntity.status(503).build();
        var resultado = servico.enviar();
        boolean revisar = resultado.falhas() > 0 || resultado.pendentesDeConferencia() > 0;
        return ResponseEntity.status(revisar ? 503 : 200).body(resultado);
    }
}
