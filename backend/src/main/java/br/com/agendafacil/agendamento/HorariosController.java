package br.com.agendafacil.agendamento;

import br.com.agendafacil.shared.Pagina;
import java.time.LocalDate;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/profissionais/{id}/horarios-disponiveis")
public class HorariosController {
    private final ConsultaHorarios consulta;

    public HorariosController(ConsultaHorarios consulta) { this.consulta = consulta; }

    @GetMapping
    @Transactional(readOnly = true)
    Pagina<HorariosLivres.Intervalo> listar(@PathVariable Long id, @RequestParam Long servicoId,
            @RequestParam LocalDate data, Pageable pagina) {
        var horarios = consulta.listar(id, servicoId, data);
        int primeiro = (int) Math.min(pagina.getOffset(), horarios.size());
        return Pagina.de(new PageImpl<>(horarios.subList(primeiro, Math.min(primeiro + pagina.getPageSize(), horarios.size())),
            pagina, horarios.size()));
    }

}
