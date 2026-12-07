package br.com.agendafacil.shared;

import java.util.List;
import org.springframework.data.domain.Page;

public record Pagina<T>(List<T> content, int number, int size, int totalPages,
                        long totalElements, int numberOfElements, boolean first, boolean last, boolean empty) {
    public static <T> Pagina<T> de(Page<T> pagina) {
        return new Pagina<>(pagina.getContent(), pagina.getNumber(), pagina.getSize(), pagina.getTotalPages(),
            pagina.getTotalElements(), pagina.getNumberOfElements(), pagina.isFirst(), pagina.isLast(), pagina.isEmpty());
    }
}
