# AgendaFácil

Plataforma de agendamento para clientes e profissionais. A aplicação inclui cadastro, login, catálogo de profissionais e gestão de serviços e horários.

[Abrir o AgendaFácil na Vercel](https://agendafacil-blush.vercel.app)

![Tela de acesso do AgendaFácil](docs/login.png)

## Sobre o projeto

Um profissional pode publicar sua especialidade, definir o preço e a duração de cada serviço e configurar os períodos em que atende. O cliente entra no catálogo para comparar as opções. A API valida a titularidade de cada alteração e rejeita períodos semanais sobrepostos. O cálculo de vagas e a reserva de atendimentos fazem parte da próxima fase.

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
docker compose config --quiet
docker compose up -d --wait --wait-timeout 90
docker compose ps
```

| Serviço | Endereço local padrão |
| --- | --- |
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

O GitHub Actions executa uma consulta autenticada no PostgreSQL e confirma que o Mailpit recebe e lista uma mensagem enviada por SMTP.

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

Abra [http://localhost:5173](http://localhost:5173). Cadastre-se como cliente ou profissional e use as mesmas credenciais para entrar. A área **Minha conta** exige uma sessão válida. O botão **Sair** encerra a sessão no navegador.

### API e testes de autenticação

| Método e caminho | Comportamento |
| --- | --- |
| `POST /api/auth/registro` | Recebe `nome`, `email`, `senha` e `perfil` (`CLIENTE` ou `PROFISSIONAL`). Retorna `201`, `400` para dados inválidos ou `409` para e-mail em uso. |
| `POST /api/auth/login` | Recebe `email` e `senha`. Retorna `200` com `token`, `tipo` e `expiraEmSegundos`, `400` para dados inválidos ou `401` para credenciais incorretas. |
| `GET /api/auth/me` | Retorna o perfil com `Authorization: Bearer <token>`. Sem um token válido, retorna `401`. |

O JWT dura uma hora por padrão. Para alterar a duração, configure `JWT_TTL` em formato ISO 8601 (por exemplo, `PT30M`). O perfil `prod` exige a chave JWT e as três variáveis de conexão ao banco. O proxy do Vite encaminha `/api` à porta 8080 no desenvolvimento. Em uma implantação, sirva a API e o front-end sob a mesma origem HTTPS e encaminhe as rotas do React para `index.html`.

Na raiz do projeto, rode `mvn -f backend/pom.xml verify` para testar a API com uma instância descartável do PostgreSQL via Testcontainers. Na pasta `frontend`, rode `npm test`, `npm run lint`, `npm run format:check` e `npm run build`. A CI executa as mesmas verificações.

## Catálogo e gestão profissional

Uma conta do tipo **Profissional**, inclusive uma criada antes desta etapa, pode acessar **Área profissional**, preencher a especialidade e publicar seu perfil. Todos os usuários autenticados podem consultar os perfis publicados e seus serviços em **Profissionais**. A apresentação é opcional. A exclusão de um perfil também exclui seus serviços, períodos semanais e bloqueios, e preserva a conta de acesso.

Na área profissional, cadastre um serviço com nome, duração em minutos e preço em reais. Em **Disponibilidade semanal**, adicione os períodos no horário de São Paulo e selecione **Salvar semana**. Um dia comporta vários períodos que podem se tocar nas extremidades. A API rejeita sobreposições e preserva a semana anterior em caso de erro. Os bloqueios descrevem exceções com início e fim específicos. O navegador exibe essas datas no fuso do dispositivo.

| Métodos | Caminho após `/api/profissionais` | Uso |
| --- | --- | --- |
| GET | raiz, `/{id}`, `/{id}/servicos` | Listar perfis, consultar um perfil ou listar seus serviços. |
| GET, PUT, DELETE | `/me` | Consultar, publicar/editar ou excluir o próprio perfil. A consulta retorna 204 enquanto o perfil estiver em branco. |
| POST | `/me/servicos` | Criar um serviço com `nome`, `duracaoMinutos` e `preco`. |
| PUT, DELETE | `/me/servicos/{id}` | Editar ou excluir um serviço próprio. |
| GET, PUT | `/me/disponibilidades` | Consultar ou substituir a semana inteira. O corpo contém `faixas`, cada uma com `diaSemana` (segunda = 1, domingo = 7), `horaInicio` e `horaFim` em horas e minutos. Uma lista vazia limpa a semana. |
| GET, POST | `/me/bloqueios` | Listar ou criar exceções com `inicio` e `fim` em ISO 8601 com fuso e `motivo`. |
| PUT, DELETE | `/me/bloqueios/{id}` | Editar ou excluir um bloqueio próprio. |

As listas de profissionais, serviços e bloqueios recebem `page` (começando por zero) e `size`. Os caminhos sob `/me` exigem perfil PROFISSIONAL. A API retorna 400 para dados inválidos, 401 para sessão inválida, 403 para perfil sem permissão e 404 para recurso inexistente ou de outro titular nas operações de gestão.
