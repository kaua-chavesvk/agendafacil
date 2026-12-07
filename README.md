# AgendaFácil

**Português** · [English](README.en.md)

Clientes encontram profissionais, escolhem um horário livre e gerenciam suas reservas. Profissionais organizam a agenda e acompanham os valores recebidos por atendimento.

[Abrir o AgendaFácil](https://agendafacil-blush.vercel.app)

## Reservas pelo celular

Em **Profissionais**, o cliente escolhe o serviço e consulta os horários no fuso de atendimento. Em **Minhas reservas**, pode reagendar, cancelar dentro do prazo ou baixar um arquivo de calendário com a nova data.

<img src="docs/reserva-celular.png" width="390" alt="Reserva de exemplo no celular com o horário reagendado e a opção de salvar no calendário">

Em **Minha conta → Avisos da agenda**, consulte as últimas alterações. Em **Minhas reservas**, filtre por nome, data no fuso da reserva e situação. Cada reserva tem seu histórico. Os registros começam na implantação do histórico, com importação dos recebimentos ainda marcados como pagos.

Em **Área profissional**, publique sua foto e personalize a apresentação. O navegador recorta a imagem e o servidor regrava a miniatura sem os metadados originais. Após a conclusão, o cliente pode avaliar o atendimento de 1 a 5 estrelas em **Minhas reservas → Histórico**. O catálogo exibe a média e o total de avaliações. Alterar a nota substitui a anterior.

## Agenda e recebimentos

O profissional configura os serviços e a disponibilidade, consulta os atendimentos na agenda e marca como recebido o valor de um serviço concluído. Em **Minha conta**, o resumo mensal mostra os valores recebidos e a receber, com exportação em CSV. Os valores são agrupados pelo mês do atendimento.

![Resumo mensal de uma conta profissional de demonstração](docs/resumo-mensal.png)

## Sobre o projeto

Um profissional pode publicar sua especialidade, definir o preço e a duração de cada serviço e configurar os períodos em que atende. O cliente entra no catálogo para comparar as opções. A API valida a titularidade de cada alteração e rejeita períodos semanais sobrepostos. O catálogo mostra os horários livres por data e serviço. Clientes podem reservar um horário disponível e acompanhar ou cancelar o atendimento em Minhas reservas.

| Camada | Tecnologias |
| --- | --- |
| Interface | React, TypeScript, Material UI e TanStack Query |
| API | Java 21, Spring Boot, Spring Security e JWT |
| Persistência | PostgreSQL, JPA e migrações Flyway |
| Validação automatizada | MockMvc, Testcontainers, Vitest e GitHub Actions |

## Implantação na Vercel

O arquivo `vercel.json` na raiz configura dois serviços. O caminho `/api/*` atende a API Java. Os demais caminhos carregam o front-end React, inclusive ao abrir diretamente uma página da aplicação.

O serviço Java usa o perfil `prod` e requer um PostgreSQL persistente. Configure `DATABASE_URL` (URL JDBC com TLS), `DATABASE_USER`, `DATABASE_PASSWORD` e `JWT_SECRET` (chave aleatória de pelo menos 32 bytes em Base64) nas variáveis do ambiente de produção. O Flyway cria o esquema ao iniciar.

Na integração Neon da Vercel, conecte o banco ao ambiente Production com o prefixo `AGENDA`. A aplicação também lê as variáveis `AGENDA_PGHOST`, `AGENDA_PGDATABASE`, `AGENDA_PGUSER` e `AGENDA_PGPASSWORD` fornecidas pela integração e usa TLS. Nesse caso, basta configurar a chave JWT separadamente.

## Ambiente local

Com Docker e o plugin Docker Compose disponíveis, execute na raiz do projeto:

```sh
export JWT_SECRET="$(openssl rand -base64 32)"
docker compose config --quiet
docker compose up --build -d --wait --wait-timeout 90
docker compose ps
```

| Serviço | Endereço local padrão |
| --- | --- |
| Aplicação completa | `http://127.0.0.1:8081` |
| PostgreSQL | `127.0.0.1:5432` |
| Mailpit SMTP | `127.0.0.1:1025` |
| Mailpit web | `http://127.0.0.1:8025` |

O usuário e o banco padrão são `agendafacil`. A senha de desenvolvimento é `agendafacil_dev`. Para ajustar valores antes da primeira inicialização, copie `.env.example` para `.env` e edite o arquivo.

## Verificação

```sh
docker compose exec postgres psql -U agendafacil -d agendafacil -c "SELECT 1;"
curl.exe --fail http://127.0.0.1:8025/api/v1/messages
```

No Linux ou macOS, use `curl` no lugar de `curl.exe`. A consulta deve retornar `1` e a API do Mailpit deve retornar JSON. Se você alterou o usuário, o banco ou a porta, use os valores do seu `.env`.

A CI constrói as duas imagens, testa o acesso à API pelo Nginx e verifica o envio de e-mail pelo Spring ao Mailpit. O ambiente `VERCEL_TOKEN` do GitHub Actions usa um segredo `VERCEL_TOKEN` com acesso ao projeto e as variáveis `VERCEL_ORG_ID` e `VERCEL_PROJECT_ID` para publicar o commit da branch main após a aprovação dos três jobs.

Use `docker compose down` para parar o ambiente e conservar os dados do PostgreSQL.

## Rodar a aplicação

Pré-requisitos adicionais: Java 21, Maven e Node.js 24 (LTS).

Em um terminal, configure o perfil de desenvolvimento e gere uma chave JWT aleatória. Os comandos abaixo são para PowerShell.

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$rng.Dispose()
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
mvn -f backend/pom.xml spring-boot:run
```

Em Bash, use `export SPRING_PROFILES_ACTIVE=dev` e `export JWT_SECRET="$(openssl rand -base64 32)"` antes do comando Maven. Se personalizou a configuração do PostgreSQL, defina também `DATABASE_URL` (URL JDBC), `DATABASE_USER` e `DATABASE_PASSWORD` com os valores correspondentes.

Em outro terminal, na raiz do projeto:

```sh
cd frontend
npm ci
npm run dev
```

Abra [http://localhost:5173](http://localhost:5173). Cadastre-se como cliente ou profissional e use as mesmas credenciais para entrar. A área **Minha conta** exige uma sessão válida. O botão **Sair** revoga a sessão no servidor.

### API e testes de autenticação

| Método e caminho | Comportamento |
| --- | --- |
| `POST /api/auth/registro` | Recebe `nome`, `email`, `senha` e `perfil` (`CLIENTE` ou `PROFISSIONAL`). Retorna `202` para cadastros válidos, inclusive quando o e-mail já existe. |
| `POST /api/auth/login` | Recebe `email` e `senha`. Retorna `204` e define um cookie HttpOnly com SameSite=Strict e Secure em produção, `400` para dados inválidos ou `401` para credenciais incorretas. |
| `GET /api/auth/me` | Retorna o perfil associado ao cookie de sessão ou `401`. |
| `POST /api/auth/logout` | Revoga a sessão e expira o cookie. |

Envie o cabeçalho `X-Agenda-Request: 1` nas operações de escrita. O login limita a 10 falhas por par e-mail/origem e 100 por origem nos últimos 15 minutos. Logins aceitos liberam a tentativa. O cadastro e o pedido de recuperação limitam por e-mail e por origem. A resposta 429 do limitador inclui `Retry-After` em segundos.

No acesso local por HTTP, use o perfil `dev` (já definido pelo Compose). Por IP de rede, configure o proxy para servir a API na mesma origem da interface. Em produção, use HTTPS e mantenha o cookie Secure. O login confirma o cookie em `/api/auth/me` antes de abrir a conta.

**Recuperação de acesso.** Em **Esqueci minha senha**, o cliente solicita um código pelo e-mail cadastrado. O código vale por 30 minutos, e um novo envio substitui o anterior. Cole-o em **Já recebi o código** ou use o link enviado quando `APP_URL_PUBLICA` estiver configurada. Em produção, configure essa variável com a origem HTTPS pública, um remetente autorizado em `LEMBRETES_REMETENTE` e o servidor SMTP descrito em Lembretes. A recuperação funciona independentemente do agendador de lembretes. Para desenvolvimento com Vite, defina `APP_URL_PUBLICA=http://localhost:5173` no backend e configure o SMTP do Mailpit. O Compose configura SMTP e o endereço da aplicação automaticamente.

Redefinir a senha encerra todas as sessões. Em **Minha conta → Sessões ativas**, é possível consultar as sessões ou encerrá-las juntas. Cinco minutos antes da expiração, a área autenticada oferece **Continuar sessão**. O custo BCrypt padrão é 12 e pode ser ajustado com `APP_BCRYPT_CUSTO` após medir a latência do ambiente. A política de novas senhas se aplica a cadastros e redefinições. Contas existentes continuam aceitando a senha anterior.

A confirmação de e-mail continua opcional para reservar e obrigatória para receber lembretes. Uma reserva por si só não atesta a posse do endereço.

O JWT dura uma hora por padrão. Para alterar a duração, configure `JWT_TTL` em formato ISO 8601 (por exemplo, `PT30M`). O perfil `prod` exige a chave JWT e as três variáveis de conexão ao banco. O proxy do Vite encaminha `/api` à porta 8080 no desenvolvimento. Em uma implantação, sirva a API e o front-end sob a mesma origem HTTPS e encaminhe as rotas do React para `index.html`.

Na raiz do projeto, rode `mvn -f backend/pom.xml verify` para testar a API com uma instância descartável do PostgreSQL via Testcontainers. Na pasta `frontend`, rode `npm test`, `npm run lint`, `npm run format:check` e `npm run build`. A CI executa as mesmas verificações.

## Catálogo e gestão profissional

Uma conta do tipo **Profissional**, inclusive uma criada antes desta etapa, pode acessar **Área profissional**, preencher a especialidade e publicar seu perfil. Todos os usuários autenticados podem consultar os perfis publicados e seus serviços em **Profissionais**. A apresentação é opcional. Atendimentos em aberto impedem retirar o perfil. Com histórico, a retirada oculta o perfil do catálogo e preserva as reservas. Sem reservas, os dados do perfil podem ser excluídos. A conta de acesso é preservada.

Na área profissional, cadastre um serviço com nome, duração em minutos e preço em reais. Em **Disponibilidade semanal**, adicione os períodos no fuso IANA cadastrado no perfil (padrão `America/Sao_Paulo`) e selecione **Salvar semana**. Um dia comporta vários períodos que podem se tocar nas extremidades. A API rejeita sobreposições e preserva a semana anterior em caso de erro. Os bloqueios descrevem exceções com início e fim específicos. O formulário interpreta e exibe essas datas no fuso do profissional. No fim de um período semanal, 00:00 representa a meia-noite do dia seguinte.

| Métodos | Caminho após `/api/profissionais` | Uso |
| --- | --- | --- |
| GET | raiz, `/{id}`, `/{id}/servicos` | Listar perfis, consultar um perfil ou listar seus serviços. |
| GET, PUT, DELETE | `/me` | Consultar, publicar/editar ou excluir o próprio perfil. A consulta retorna 204 enquanto o perfil estiver em branco. |
| POST | `/me/servicos` | Criar um serviço com `nome`, `duracaoMinutos` e `preco`. |
| PUT, DELETE | `/me/servicos/{id}` | Editar ou excluir um serviço próprio. |
| GET, PUT | `/me/disponibilidades` | Consultar ou substituir a semana inteira. O corpo contém `faixas`, cada uma com `diaSemana` (segunda = 1, domingo = 7), `horaInicio` e `horaFim` em horas e minutos. Uma lista vazia limpa a semana. |
| GET, POST | `/me/bloqueios` | Listar ou criar exceções com `inicio` e `fim` em ISO 8601 com fuso e `motivo`. |
| PUT, DELETE | `/me/bloqueios/{id}` | Editar ou excluir um bloqueio próprio. |

As listas de profissionais, serviços e bloqueios recebem `page` (começando por zero) e `size` (até 100). Os caminhos sob `/me` exigem perfil PROFISSIONAL. A API retorna 400 para dados inválidos, 401 para sessão inválida, 403 para perfil sem permissão e 404 para recurso inexistente ou de outro titular nas operações de gestão.

### Consultar horários livres

Em **Profissionais**, abra **Ver serviços**, selecione **Ver horários livres** e escolha a data no fuso do profissional. Cada período livre é dividido pela duração do serviço, a partir do início do expediente ou do fim de uma ocupação. A consulta exclui horários passados, bloqueios e agendamentos ativos.

A rota autenticada `GET /api/profissionais/{id}/horarios-disponiveis?data=2030-01-06&servicoId=1` aceita `page` e `size`. Cada item contém `inicio` e `fim` em UTC.

### Reservas

No catálogo, escolha **Reservar** ao lado do horário. Cliente e profissional acompanham seus atendimentos em **Minhas reservas**. O cancelamento libera o horário. O prazo padrão é de duas horas antes do início e pode ser ajustado com `CANCELAMENTO_ANTECEDENCIA` (exemplo: `PT4H`).

A API recebe `profissionalId`, `servicoId` e `inicio` em `POST /api/agendamentos`. Consulte `GET /api/agendamentos/meus` e cancele com `PATCH /api/agendamentos/{id}/cancelar?versao={versao}`. Dois pedidos concorrentes pelo mesmo horário resultam em uma confirmação (201) e um conflito (409).

### Agenda do profissional

![Agenda diária com uma consulta e um intervalo no fuso do profissional](docs/agenda.png)

Em **Minha agenda**, alterne entre **Dia** e **Semana**. O calendário usa o fuso IANA cadastrado no perfil, destaca o expediente e mostra bloqueios e reservas. Clique em uma reserva para consultar o cliente e o serviço. Após o término, o profissional pode selecionar **Concluir atendimento**. A agenda atualiza ao recuperar o foco e a cada minuto.

| Operação | Requisição | Resposta |
| --- | --- | --- |
| Consultar calendário próprio | `GET /api/profissionais/me/agenda?inicio=2030-01-06T00:00:00Z&fim=2030-01-13T00:00:00Z` | Eventos sobrepostos ao período, com início inclusivo e fim exclusivo. Reservas canceladas são omitidas. |
| Concluir atendimento | `PATCH /api/agendamentos/{id}/concluir` | 204 ao concluir ou repetir a operação. 403 para clientes, 404 para reserva de outro titular e 409 para reserva futura ou cancelada. |

### Lembretes

O processo Spring verifica as reservas confirmadas das próximas 24 horas a cada 15 minutos. Envia a data no fuso do profissional e registra a entrega ao SMTP no PostgreSQL. Transações concorrentes pulam registros em processamento. Uma falha no SMTP deixa a reserva elegível para uma nova tentativa. Se o processo cair entre a aceitação pelo SMTP e o commit, uma nova tentativa poderá repetir a mensagem.

O Compose usa Mailpit. Veja as mensagens em [localhost:8025](http://localhost:8025). Para entrega externa, configure um remetente autorizado em `LEMBRETES_REMETENTE` e o servidor SMTP com as variáveis `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` e as opções de TLS do provedor. Ative com `LEMBRETES_ATIVOS=true`. O envio em produção fica desativado por padrão. Em processo contínuo, o modo local verifica a agenda a cada 15 minutos. Na Vercel, use `LEMBRETES_MODO=externo` e configure `LEMBRETES_CHAVE` com o mesmo segredo na produção e no GitHub Actions. Após configurar o SMTP e publicar, defina a variável de repositório `LEMBRETES_ATIVOS=true`. O workflow Lembretes de atendimento solicita o envio a cada 15 minutos e também permite execução manual.

### Teste de ponta a ponta

Com a aplicação de teste rodando via Compose, execute na pasta `frontend`:

```sh
npm ci
npx playwright install chromium
npm run test:e2e
```

O teste usa duas sessões independentes de navegador, cria contas fictícias, reserva pelo catálogo, abre o atendimento na agenda profissional e verifica que o cancelamento libera o horário. Use `AGENDA_E2E_URL` para alterar o endereço local padrão `http://127.0.0.1:8081`.

O disparo de lembretes processa até 100 reservas por execução. Se o resultado do envio for incerto, a rotina sinaliza a pendência e evita repetir o envio. Confira o provedor antes de liberar outra tentativa no banco. O contador de enviados representa aceitação pelo SMTP.

Em **Minha conta**, solicite o código de confirmação e cole o código recebido. Ele vale por 20 minutos. O reenvio fica disponível após 15 minutos. Os lembretes exigem e-mail confirmado, inclusive para contas existentes. Na área profissional, desative serviços com reservas para interromper novas marcações e preservar o histórico.

### Reagendamento e condições da reserva

Clientes podem escolher **Reagendar** em **Minhas reservas** até o prazo de cancelamento. A troca mantém o serviço e o preço original, requer a mesma duração e valida a nova vaga antes de liberar a antiga. O pedido `PATCH /api/agendamentos/{id}/reagendar` recebe `inicio` em UTC e a `versao` atual da reserva. Uma vaga indisponível ou uma alteração concorrente retorna 409. A troca usa o fuso atual do profissional e reinicia o controle de lembretes.

A partir da migração V8, novas reservas registram o preço e o fuso no momento da marcação. Para reservas antigas, o sistema conserva o fuso cadastrado na migração e deixa o preço desconhecido. A busca por nome ou especialidade usa `GET /api/profissionais?busca=...`.
