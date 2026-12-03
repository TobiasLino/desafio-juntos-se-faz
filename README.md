# Juntos Se Faz — API de pedidos e pagamentos

API REST para cadastro de usuários, criação de pedidos e pagamentos Pix, consulta de transações e processamento de webhooks. O projeto foi desenvolvido para o desafio técnico de Desenvolvedor Back-end Júnior.

**Objetivo:** demonstrar uma API de pagamentos com validação, autenticação, autorização por titular, persistência, integração externa e documentação OpenAPI.

## Tecnologias e arquitetura

- Java 17 e Spring Boot (Spring MVC, Spring Data JPA e Spring Security).
- PostgreSQL; H2 em modo PostgreSQL para testes automatizados.
- Liquibase para migrations e versionamento do schema.
- Springdoc OpenAPI/Swagger UI.
- Resilience4j para retry e circuit breaker na integração com o gateway.
- JUnit, Mockito, Spring MockMvc, WireMock e JaCoCo.
- Docker e Docker Compose para build, execução e testes.

A aplicação separa a API (`restapi`), as entidades e regras de negócio (`domain`) e as integrações/configurações (`infra`). O cliente escolhe Pix ao iniciar um pagamento; o serviço persiste o estado local e integra com o gateway Juntos Se Faz. Clientes consultam somente os próprios pedidos e pagamentos; operadores podem consultar todos os pedidos.

## Como executar com Docker Compose

O Docker Compose compila e executa a aplicação e o PostgreSQL. **Não é necessário instalar Java, Maven ou PostgreSQL na máquina.**

Pré-requisitos:

- Docker com Docker Compose.
- Portas `8080` (API) e `5432` (PostgreSQL) livres, ou configure outra porta do host no `.env`.

Clone o repositório e entre na pasta:

```bash
git clone https://github.com/TobiasLino/desafio-juntos-se-faz.git
cd desafio-juntos-se-faz
```

### Configuração do `.env`

Crie o arquivo local a partir do exemplo:

**Windows PowerShell**

```powershell
Copy-Item .env.example .env
```

**Linux/macOS**

```bash
cp .env.example .env
```

Edite `.env` e substitua os placeholders:

| Variável | Finalidade |
|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Banco e credenciais do PostgreSQL local |
| `POSTGRES_PORT` | Porta do PostgreSQL publicada na máquina |
| `JWT_SECRET` | Segredo aleatório de assinatura JWT; use pelo menos 32 bytes para HS256 |
| `JWT_EXPIRATION_SECONDS` | Validade do token, em segundos |
| `PAYMENT_GATEWAY_BASE_URL` | URL base da API do gateway; por padrão aponta ao ambiente de staging |
| `PAYMENT_GATEWAY_TOKEN` | Token Bearer do gateway |
| `PAYMENT_GATEWAY_CONNECT_TIMEOUT`, `PAYMENT_GATEWAY_READ_TIMEOUT` | Timeouts da integração |
| `PAYMENT_GATEWAY_WEBHOOK_SECRET` | Segredo compartilhado validado pelo endpoint de webhook |
| `OPERATOR_EMAIL`, `OPERATOR_PASSWORD` | Credenciais opcionais para provisionar um usuário operador |

`JWT_SECRET`, `PAYMENT_GATEWAY_TOKEN` e `PAYMENT_GATEWAY_WEBHOOK_SECRET` são obrigatórios. Gere um segredo aleatório para o JWT e use credenciais apropriadas do ambiente de testes do gateway. Os valores do `.env.example` são somente placeholders. O Compose lê `.env` automaticamente; não publique nem compartilhe esse arquivo. Ele já está listado no `.gitignore`.

Inicie os containers:

```bash
docker compose up -d --build
```

O Liquibase cria o schema automaticamente. A API fica disponível em `http://localhost:8080` e o Swagger UI em `http://localhost:8080/swagger-ui/index.html`. Consulte os logs com `docker compose logs -f payments-api` e encerre os containers com `docker compose down`.

Na inicialização, o Liquibase também carrega dados fictícios de demonstração: três clientes e quatro pedidos com diferentes estados de pedido e pagamento. Os registros usam identificadores e códigos Pix demonstrativos, não cobranças reais. O changelog cria somente usuários `CLIENT`; o único operador continua sendo provisionado pela configuração `OPERATOR_EMAIL` e `OPERATOR_PASSWORD` do `.env`.

Para executar os testes sem instalar ferramentas Java localmente:

```bash
docker compose --profile test run --rm --build tests
```

O relatório JaCoCo é gerado em `target/site/jacoco/` durante a execução dos testes no container.

## API e autenticação

O OpenAPI é servido em `http://localhost:8080/v3/api-docs`. No Swagger UI, use **Try it out** para testar os endpoints:

1. Cadastre um usuário em `POST /auth/register` e autentique em `POST /auth/login`.
2. Copie o JWT devolvido pelo login e informe-o em **Authorize**.
3. Use as operações de pedidos e pagamentos. O token deve ser enviado como `Authorization: Bearer <token>`.
4. O webhook `POST /webhooks/payments/juntos-se-faz` não requer JWT; envie `X-Webhook-Secret`, configurado por `PAYMENT_GATEWAY_WEBHOOK_SECRET`.

| Método | Endpoint | Descrição | Autenticação |
|---|---|---|---|
| `POST` | `/auth/register` | Cadastra usuário cliente | Não |
| `POST` | `/auth/login` | Autentica e devolve JWT | Não |
| `POST` | `/orders` | Cria pedido vinculado ao usuário autenticado | JWT |
| `GET` | `/orders` | Lista os pedidos do cliente ou todos para operador | JWT |
| `GET` | `/orders/{id}` | Consulta pedido próprio; operador pode consultar qualquer pedido | JWT |
| `POST` | `/orders/{id}/cancel` | Cancela pedido conforme as transições permitidas | JWT |
| `POST` | `/orders/{id}/payments` | Solicita pagamento Pix; aceita `Idempotency-Key` | JWT |
| `GET` | `/orders/{id}/payments/latest` | Consulta o pagamento mais recente | JWT |
| `POST` | `/webhooks/payments/juntos-se-faz` | Processa evento do gateway de forma idempotente | `X-Webhook-Secret` |

Pedidos de outro cliente são tratados como inexistentes e respondem `404`, evitando revelar sua existência. Um operador provisionado pelas variáveis de ambiente pode consultar todos os pedidos. O cadastro público cria usuários com papel `CLIENT`.

As respostas seguem códigos HTTP apropriados: `400` para entrada inválida, `401` para ausência ou invalidade do JWT em rotas protegidas, `403` para segredo de webhook inválido, `404` para recurso ausente ou sem autorização de titular, `409` para conflito/idempotência ou transição inválida, e `500` para erros inesperados.

## Persistência e integração de pagamentos

O PostgreSQL é executado pelo Compose e inicializado pelo Liquibase. Os dados permanecem no container do banco enquanto ele existir; `docker compose down` remove os containers. Não há volume persistente configurado.

A integração selecionada é o gateway de pagamentos **Juntos Se Faz**, configurado por `PAYMENT_GATEWAY_BASE_URL` e `PAYMENT_GATEWAY_TOKEN`. Para cada cobrança, o serviço grava um pagamento local pendente, envia valor, moeda, método Pix, referência e chave de idempotência, e associa à transação local o identificador, status e código Pix recebidos. Webhooks validados atualizam o pagamento e registram eventos; `event_id` repetido não reaplica a mudança. Os testes automatizados isolam o serviço externo usando WireMock.

## Testes

Execute a suíte pelo perfil Docker:

```bash
docker compose --profile test run --rm --build tests
```

Os testes cobrem regras de pedidos, usuários e pagamentos, handlers de exceção, serialização e cliente do gateway, idempotência de webhooks, validação, autenticação, isolamento de dados por titular e documentação OpenAPI. O relatório HTML JaCoCo fica em `target/site/jacoco/index.html`.

## Uso de inteligência artificial

GitHub Copilot e Manus AI foram usados como apoio durante a análise dos requisitos, implementação/refinamento das regras de negócio e integração, produção de testes e elaboração da documentação. O auxílio teve como finalidade acelerar a exploração e a escrita, sem substituir a compreensão das decisões do projeto. O código foi revisado quanto à consistência com os contratos e regras, compilado e validado pela suíte automatizada; os testes de integração simulam o gateway com WireMock e o Compose é validado com `docker compose config`.

## Entrega

- **Repositório:** https://github.com/TobiasLino/desafio-juntos-se-faz
- **Integração de pagamento:** Juntos Se Faz (staging)
- **Swagger UI local:** http://localhost:8080/swagger-ui/index.html
