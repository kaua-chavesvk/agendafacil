package br.com.agendafacil.profissional;

import br.com.agendafacil.shared.exception.ApiException;
import br.com.agendafacil.shared.exception.ErroApi;
import br.com.agendafacil.usuario.Usuario;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Base64;
import javax.imageio.ImageIO;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ApresentacaoController {
    private final JdbcTemplate db;

    ApresentacaoController(JdbcTemplate db) { this.db = db; }

    record Apresentacao(byte[] foto, BigDecimal media, long quantidade) {}
    record Foto(@NotBlank @Size(max=350000) String jpeg) {}
    record Nota(@Min(1) @Max(5) int nota) {}

    @GetMapping("/profissionais/{id}/apresentacao")
    Apresentacao consultar(@PathVariable long id, @AuthenticationPrincipal Usuario usuario) {
        return db.query("""
            SELECT p.foto, (SELECT avg(nota) FROM agendamento WHERE profissional_id=p.id),
                   (SELECT count(nota) FROM agendamento WHERE profissional_id=p.id)
            FROM profissional p WHERE p.id=? AND (p.ativo OR p.usuario_id=?)
            """, (rs,i) -> new Apresentacao(rs.getBytes(1),rs.getBigDecimal(2),rs.getLong(3)),
            id, usuario.getId()).stream().findFirst().orElseThrow(this::ausente);
    }

    @PutMapping("/profissionais/me/foto")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void foto(@AuthenticationPrincipal Usuario usuario, @Valid @RequestBody Foto foto) {
        byte[] limpa;
        try (var entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(foto.jpeg())))) {
            var leitores = ImageIO.getImageReaders(entrada);
            if (!leitores.hasNext()) throw new IOException();
            var leitor = leitores.next();
            try {
                leitor.setInput(entrada);
                if (!leitor.getFormatName().equalsIgnoreCase("JPEG") || leitor.getWidth(0)>512 || leitor.getHeight(0)>512)
                    throw new IOException();
                var saida = new ByteArrayOutputStream();
                if (!ImageIO.write(leitor.read(0),"jpeg",saida)) throw new IOException();
                limpa = saida.toByteArray();
            } finally {
                leitor.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST,new ErroApi("FOTO_INVALIDA","Selecione uma foto válida."));
        }
        if (db.update("UPDATE profissional SET foto=? WHERE usuario_id=?",limpa,usuario.getId())==0) throw ausente();
    }

    @DeleteMapping("/profissionais/me/foto")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remover(@AuthenticationPrincipal Usuario usuario) {
        if (db.update("UPDATE profissional SET foto=NULL WHERE usuario_id=?",usuario.getId())==0) throw ausente();
    }

    @PutMapping("/agendamentos/{id}/avaliacao")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void avaliar(@AuthenticationPrincipal Usuario usuario, @PathVariable long id, @Valid @RequestBody Nota nota) {
        if (db.update("UPDATE agendamento SET nota=? WHERE id=? AND cliente_id=? AND status='CONCLUIDO'",
            nota.nota(),id,usuario.getId())==0) throw ausente();
    }

    private ApiException ausente() {
        return new ApiException(HttpStatus.NOT_FOUND,new ErroApi("NAO_ENCONTRADO","Registro indisponível."));
    }
}
