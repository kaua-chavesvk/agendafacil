# AgendaFácil

**Português** · [English](README.en.md)

Clientes encontram profissionais, reservam horários e reagendam pelo celular. Profissionais gerenciam a agenda, bloqueiam intervalos e acompanham os recebimentos.

[Abrir o site](https://agendafacil-blush.vercel.app) · [Guia técnico](docs/guia.md) · [Testes e publicação](https://github.com/kaua-chavesvk/agendafacil/actions/workflows/ci.yml)

## Arquitetura

```mermaid
flowchart LR
    UI["React + TypeScript"] -->|HTTPS /api| API["Spring Boot · Java 21"]
    API -->|JPA + JDBC| DB[(PostgreSQL)]
    API -->|SMTP| Mail["Mailpit / SMTP"]
    Actions["GitHub Actions"] -->|POST| API
```

## Três decisões técnicas

1. **Proteger o horário no banco.** Duas requisições podem enxergar a mesma vaga. A transação valida a disponibilidade e uma [restrição de exclusão do PostgreSQL](backend/src/main/resources/db/migration/V4__agendamento.sql) impede reservas sobrepostas para o mesmo profissional.
2. **Usar JPA no catálogo e JDBC nas reservas.** O catálogo usa repositórios Spring Data JPA para perfis e serviços. O [ReservaService](backend/src/main/java/br/com/agendafacil/agendamento/ReservaService.java) define quem pode alterar uma reserva e em que prazo. O [repositório JDBC](backend/src/main/java/br/com/agendafacil/agendamento/jdbc/ReservaJdbcRepository.java) executa as consultas e os bloqueios no PostgreSQL.
3. **Preservar o combinado com o cliente.** A reserva guarda preço, duração e fuso. O reagendamento valida a nova vaga antes de liberar a antiga, preserva preço e duração e aplica o fuso atual do profissional.

## Como rodar em 2 minutos

Com Docker Compose e OpenSSL instalados, execute na raiz em Bash. O primeiro download das imagens pode levar mais tempo.

```sh
export JWT_SECRET="$(openssl rand -base64 32)"
docker compose up --build -d --wait --wait-timeout 90
```

Abra [a aplicação local](http://127.0.0.1:8081) e [a caixa de e-mails de teste](http://127.0.0.1:8025). Cadastre um profissional, publique um serviço e defina horários. Em outra janela privada, entre como cliente e faça uma reserva.

## Como provar que a vaga é única

O [relatório da CI](https://github.com/kaua-chavesvk/agendafacil/actions/workflows/ci.yml) publica a cobertura de Java e TypeScript como artefatos. Com o Compose em execução, consulte [Swagger UI](http://127.0.0.1:8081/api/docs) e [health check](http://127.0.0.1:8081/api/health).

O [teste de concorrência](backend/src/test/java/br/com/agendafacil/profissional/ReservaIntegrationTest.java) sincroniza duas threads com uma barreira. Dois clientes pedem o mesmo horário. O teste exige **um HTTP 201, um HTTP 409 e uma única reserva no PostgreSQL**. A mesma classe cobre cancelamento, reagendamento, conclusão e recebimento.

Com Java 21, Maven e Docker disponíveis, execute o teste isolado.

```sh
mvn -f backend/pom.xml -Dtest=ReservaIntegrationTest verify
```

Na [tela de horários livres](frontend/src/features/disponibilidade/HorariosLivres.test.tsx), os testes verificam a confirmação da reserva e a remoção da vaga quando outro cliente a ocupa primeiro. Para rodá-los, execute `npm ci` e depois `npm test -- HorariosLivres` na pasta `frontend`.

## O produto

Os lembretes liberam o bloqueio do banco antes de chamar o SMTP. Um reagendamento durante o envio pode fazer o e-mail chegar com o horário anterior. O token da tentativa preserva o lembrete da nova data no banco. Manter o bloqueio até o SMTP responder faria o reagendamento esperar pelo provedor. O painel mostra o horário vigente. [Detalhes da operação](docs/guia.md).

![Agenda profissional com uma consulta e um intervalo](docs/agenda.png)

[Reserva no celular](docs/reserva-celular.png) · [Painel financeiro](docs/resumo-mensal.png) · [API, segurança e operação](docs/guia.md)

O domínio usa português para manter as regras próximas do vocabulário dos usuários brasileiros. Infraestrutura, bibliotecas e campos de paginação seguem as convenções em inglês do ecossistema.

## Licença

[MIT](LICENSE) © 2026 kaua-chavesvk.
