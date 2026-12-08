package br.com.agendafacil.agendamento;

import br.com.agendafacil.agendamento.ReservaDtos.Grupo;
import br.com.agendafacil.agendamento.ReservaDtos.Movimento;
import br.com.agendafacil.agendamento.ReservaDtos.Mudanca;
import br.com.agendafacil.agendamento.ReservaDtos.Pedido;
import br.com.agendafacil.agendamento.ReservaDtos.Reserva;
import br.com.agendafacil.shared.Pagina;
import br.com.agendafacil.usuario.Usuario;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/agendamentos")
public class ReservasController {
    private final ReservaService reservas;

    public ReservasController(ReservaService reservas) {
        this.reservas = reservas;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> reservar(@AuthenticationPrincipal Usuario usuario, @Valid @RequestBody Pedido pedido) {
        return reservas.reservar(usuario, pedido);
    }

    @GetMapping("/meus")
    public Pagina<Reserva> meus(@AuthenticationPrincipal Usuario usuario, Pageable pagina,
                              @RequestParam(defaultValue = "TODAS") Grupo grupo,
                              @RequestParam(required=false) LocalDate data,
                              @RequestParam(defaultValue="") String nome,
                              @RequestParam(defaultValue="") String situacao) {
        return reservas.meus(usuario, pagina, grupo, data, nome, situacao);
    }

    @GetMapping("/avisos")
    public Pagina<Movimento> avisos(@AuthenticationPrincipal Usuario usuario, Pageable pagina,
                                  @RequestParam(required=false) Long reserva) {
        return reservas.avisos(usuario, pagina, reserva);
    }

    @PatchMapping("/{id}/reagendar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reagendar(@AuthenticationPrincipal Usuario usuario, @PathVariable long id,
                          @Valid @RequestBody Mudanca pedido) {
        reservas.reagendar(usuario, id, pedido);
    }

    @PatchMapping("/{id}/cancelar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelar(@AuthenticationPrincipal Usuario usuario, @PathVariable long id, @RequestParam(required=false) Long versao) {
        reservas.cancelar(usuario, id, versao);
    }

    @PatchMapping("/{id}/recebimento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void receber(@AuthenticationPrincipal Usuario usuario, @PathVariable long id,
                        @RequestParam boolean recebido, @RequestParam long versao) {
        reservas.receber(usuario, id, recebido, versao);
    }

    @PatchMapping("/{id}/concluir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void concluir(@AuthenticationPrincipal Usuario usuario, @PathVariable long id) {
        reservas.concluir(usuario, id);
    }
}
