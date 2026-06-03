# gubee-stock-reconciliation

Serviço em Java/Spring Boot que recebe eventos de estoque e pedidos, mantém o saldo atual por `accountId` + `sku` e guarda um histórico de auditoria para mostrar como o saldo foi formado.

## Tecnologias

- Java 21
- Spring Boot 4
- Spring WebMVC, Validation e Data JPA
- PostgreSQL com Flyway
- Kafka como notificação depois da reconciliação
- Testcontainers nos testes de integração
- OpenAPI/Swagger com springdoc
- Logback com logs em JSON

## Como rodar

Com o Docker disponível, um comando sobe tudo (PostgreSQL, Kafka e a aplicação):

```bash
docker compose up --build
```

A aplicação é compilada dentro do próprio Docker (multi-stage), então não é preciso ter Java ou Maven instalados. Para rodar em background, use `docker compose up --build -d`; para derrubar, `docker compose down` (ou `down -v` para apagar também os dados do banco).

Se preferir rodar a aplicação na máquina (precisa de Java 21), suba só a infraestrutura no Docker e rode a app pelo Maven:

```bash
docker compose up -d postgres kafka
./mvnw spring-boot:run
```

Endereços principais:

- API: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

## Endpoints

- `POST /events`: recebe e processa um evento. Responde com o status (`PROCESSED`, `IGNORED`, `PENDING` ou `INCONSISTENT`) e o saldo atual.
- `GET /stocks/{accountId}/{sku}`: saldo atual.
- `GET /stocks/{accountId}/{sku}/history`: linha do tempo da auditoria.
- `GET /events?status=PENDING`: lista eventos por status. Também aceita `PROCESSED`, `IGNORED` e `INCONSISTENT`.
- `GET /inconsistencies`: lista os eventos inconsistentes.

## Exemplos

Ajuste inicial:

```bash
curl -X POST http://localhost:8080/events \
  -H 'Content-Type: application/json' \
  -d '{
    "eventId": "evt-001",
    "type": "STOCK_ADJUSTED",
    "occurredAt": "2026-05-28T10:00:00Z",
    "accountId": "account-001",
    "sku": "ABC-123",
    "available": 10,
    "reason": "manual_adjustment"
  }'
```

Pedido criado:

```bash
curl -X POST http://localhost:8080/events \
  -H 'Content-Type: application/json' \
  -d '{
    "eventId": "evt-002",
    "type": "ORDER_CREATED",
    "occurredAt": "2026-05-28T10:05:00Z",
    "marketplace": "MERCADO_LIVRE",
    "accountId": "account-001",
    "externalOrderId": "ML-123456",
    "sku": "ABC-123",
    "quantity": 2
  }'
```

Saldo:

```bash
curl http://localhost:8080/stocks/account-001/ABC-123
```

Histórico:

```bash
curl http://localhost:8080/stocks/account-001/ABC-123/history
```

### Collection Bruno e demo

Além dos `curl` acima, dá para exercitar os 8 cenários do desafio de duas formas:

- **Collection Bruno** em [`bruno/`](bruno/): abra a pasta no [Bruno](https://www.usebruno.com/), selecione o environment `Local` (`baseUrl = http://localhost:8080`) e rode. Tem uma pasta por cenário (`01-ajuste-inicial` até `08-recomposicao-marketplace`), mais `09-auditoria`, com asserts em cada request. Cada cenário usa um SKU próprio (`ABC-1` até `ABC-8`), então não interferem uns nos outros.
- **Script de demo** [`examples/demo.sh`](examples/demo.sh): roda os 8 cenários via `curl` (use `jq` para a saída formatada). É o jeito recomendado de mostrar o cenário 7 (concorrência), porque dispara dois pedidos ao mesmo tempo de verdade, coisa que o Bruno, sendo sequencial, não faz.

```bash
# com a aplicação no ar:
./examples/demo.sh
# ou apontando para outro host/porta:
BASE=http://localhost:8080 ./examples/demo.sh
```

Para repetir os cenários do zero (a idempotência impede reaplicar o mesmo `eventId`), reinicie o banco: `docker compose down -v && docker compose up --build -d`.

## Testes

```bash
./mvnw test
```

Tem testes unitários para as regras principais e testes de integração com Testcontainers para PostgreSQL e Kafka. Sem Docker, os testes de Testcontainers são pulados; com Docker ativo, eles rodam os cenários do desafio, incluindo concorrência no mesmo SKU.

## Logs

A aplicação emite logs estruturados em JSON (um evento por linha, formato NDJSON), via Logback com o `LogstashEncoder`. Cada linha traz `@timestamp`, `level`, `logger_name`, `thread_name` e o campo `service`. Os eventos de negócio ainda incluem os campos `eventId`, `type`, `status`, `accountId` e `sku`, o que permite filtrar e correlacionar facilmente.

Como visualizar:

- **Docker Desktop (mais fácil):** abra o Docker Desktop, vá em **Containers**, clique no container `gubee-stock-app` e abra a aba **Logs**. Dá para rolar, buscar e acompanhar em tempo real, sem terminal.
- **Terminal (Docker):** `docker compose logs -f app`.
- **Terminal (Maven):** os logs saem no console onde a aplicação está rodando.

Por serem JSON, também dá para filtrar com `jq`. Por exemplo, ver só os eventos processados:

```bash
docker compose logs --no-log-prefix app | jq -c 'select(.message == "stock event processed") | {eventId, type, status, sku}'
```

## Limitações conhecidas

- O Kafka publica uma notificação depois do commit, mas não há outbox transacional.
- A reversão de pedido confia na `quantity` do próprio evento, e não na do `ORDER_CREATED` original (mais detalhes no `DECISIONS.md`).
- Evento `INCONSISTENT` não é reprocessado sozinho depois de um ajuste futuro de estoque.
- O estoque é controlado por `accountId` + `sku`; o marketplace fica guardado para rastreabilidade e para a deduplicação lógica dos pedidos.
- Não tem autenticação, autorização, métricas de negócio nem observabilidade distribuída.
