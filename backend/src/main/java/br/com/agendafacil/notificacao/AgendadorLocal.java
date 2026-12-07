package br.com.agendafacil.notificacao;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name="app.lembretes.modo", havingValue="local", matchIfMissing=true)
class AgendadorLocal {
    private final ObjectProvider<Lembretes> lembretes;

    AgendadorLocal(ObjectProvider<Lembretes> lembretes) {
        this.lembretes = lembretes;
    }

    @Scheduled(fixedDelayString="PT15M")
    void executar() {
        lembretes.ifAvailable(Lembretes::enviar);
    }
}
