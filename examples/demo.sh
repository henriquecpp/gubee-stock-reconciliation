#!/usr/bin/env bash
#
# Demo executavel dos 8 cenarios minimos do desafio Gubee Stock Reconciliation.
#
# Uso:
#   ./examples/demo.sh                 # usa http://localhost:8080
#   BASE=http://host:porta ./examples/demo.sh
#
# Pre-requisitos: aplicacao no ar (./mvnw spring-boot:run) e 'curl'.
# 'jq' e opcional (so deixa a saida mais bonita).
#
# Cada cenario usa um SKU proprio (ABC-1 .. ABC-8) na conta account-001,
# entao os cenarios sao independentes entre si. Para repetir do zero,
# reinicie o banco:  docker compose down -v && docker compose up --build -d
#
set -uo pipefail

BASE="${BASE:-http://localhost:8080}"
ACCOUNT="account-001"
MK="MERCADO_LIVRE"

if command -v jq >/dev/null 2>&1; then PP() { jq .; }; else PP() { cat; }; fi

post() { # json
  curl -s -X POST "$BASE/events" -H 'Content-Type: application/json' -d "$1" | PP
}
get_stock() { # sku
  echo "-> GET /stocks/$ACCOUNT/$1"
  curl -s "$BASE/stocks/$ACCOUNT/$1" | PP
}
title() { echo; echo "============================================================"; echo "$1"; echo "============================================================"; }

# Pre-flight: aplicacao no ar?
if ! curl -sf "$BASE/v3/api-docs" >/dev/null 2>&1; then
  echo "ERRO: a aplicacao nao respondeu em $BASE"
  echo "Suba o stack primeiro:  docker compose up --build -d"
  exit 1
fi

# Pre-flight: banco limpo? A demo usa eventIds fixos; rodar sobre dados de uma
# execucao anterior faz a idempotencia retornar IGNORED em tudo e parece quebrado.
if curl -sf "$BASE/stocks/$ACCOUNT/ABC-1" >/dev/null 2>&1; then
  echo "AVISO: ja existem dados desta demo no banco (ABC-1 encontrado)."
  echo "Reinicie do zero para ver os status corretos:"
  echo "  docker compose down -v && docker compose up --build -d"
  exit 1
fi

# ------------------------------------------------------------
title "Cenario 1 - Ajuste inicial (espera saldo = 10) [sku ABC-1]"
post '{"eventId":"d1-001","type":"STOCK_ADJUSTED","occurredAt":"2026-05-28T10:00:00Z","accountId":"'$ACCOUNT'","sku":"ABC-1","available":10,"reason":"manual_adjustment"}'
get_stock "ABC-1"

# ------------------------------------------------------------
title "Cenario 2 - Pedido baixa estoque (10 - 2 = 8) [sku ABC-2]"
post '{"eventId":"d2-001","type":"STOCK_ADJUSTED","occurredAt":"2026-05-28T10:00:00Z","accountId":"'$ACCOUNT'","sku":"ABC-2","available":10,"reason":"init"}'
post '{"eventId":"d2-002","type":"ORDER_CREATED","occurredAt":"2026-05-28T10:05:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D2-ML-1","sku":"ABC-2","quantity":2}'
get_stock "ABC-2"

# ------------------------------------------------------------
title "Cenario 3 - Cancelamento devolve estoque (volta a 10) [sku ABC-3]"
post '{"eventId":"d3-001","type":"STOCK_ADJUSTED","occurredAt":"2026-05-28T10:00:00Z","accountId":"'$ACCOUNT'","sku":"ABC-3","available":10,"reason":"init"}'
post '{"eventId":"d3-002","type":"ORDER_CREATED","occurredAt":"2026-05-28T10:05:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D3-ML-1","sku":"ABC-3","quantity":2}'
post '{"eventId":"d3-003","type":"ORDER_CANCELLED","occurredAt":"2026-05-28T10:10:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D3-ML-1","sku":"ABC-3","quantity":2}'
get_stock "ABC-3"
echo "-> GET /stocks/$ACCOUNT/ABC-3/history (rastreabilidade)"
curl -s "$BASE/stocks/$ACCOUNT/ABC-3/history" | PP

# ------------------------------------------------------------
title "Cenario 4 - Evento duplicado por eventId (2o envio = IGNORED, saldo segue 8) [sku ABC-4]"
post '{"eventId":"d4-001","type":"STOCK_ADJUSTED","occurredAt":"2026-05-28T10:00:00Z","accountId":"'$ACCOUNT'","sku":"ABC-4","available":10,"reason":"init"}'
echo "-- 1o envio do pedido (PROCESSED):"
post '{"eventId":"d4-002","type":"ORDER_CREATED","occurredAt":"2026-05-28T10:05:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D4-ML-1","sku":"ABC-4","quantity":2}'
echo "-- 2o envio, MESMO eventId (IGNORED):"
post '{"eventId":"d4-002","type":"ORDER_CREATED","occurredAt":"2026-05-28T10:05:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D4-ML-1","sku":"ABC-4","quantity":2}'
get_stock "ABC-4"

# ------------------------------------------------------------
title "Cenario 5 - Cancelamento duplicado (eventIds diferentes, 2o = IGNORED, saldo segue 10) [sku ABC-5]"
post '{"eventId":"d5-001","type":"STOCK_ADJUSTED","occurredAt":"2026-05-28T10:00:00Z","accountId":"'$ACCOUNT'","sku":"ABC-5","available":10,"reason":"init"}'
post '{"eventId":"d5-002","type":"ORDER_CREATED","occurredAt":"2026-05-28T10:05:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D5-ML-1","sku":"ABC-5","quantity":2}'
echo "-- 1o cancelamento (PROCESSED, volta a 10):"
post '{"eventId":"d5-003","type":"ORDER_CANCELLED","occurredAt":"2026-05-28T10:10:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D5-ML-1","sku":"ABC-5","quantity":2}'
echo "-- 2o cancelamento, mesmo pedido, eventId diferente (IGNORED):"
post '{"eventId":"d5-004","type":"ORDER_CANCELLED","occurredAt":"2026-05-28T10:11:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D5-ML-1","sku":"ABC-5","quantity":2}'
get_stock "ABC-5"

# ------------------------------------------------------------
title "Cenario 6 - Cancelamento ANTES do pedido (PENDING e depois reprocessado, saldo 10) [sku ABC-6]"
post '{"eventId":"d6-001","type":"STOCK_ADJUSTED","occurredAt":"2026-05-28T10:00:00Z","accountId":"'$ACCOUNT'","sku":"ABC-6","available":10,"reason":"init"}'
echo "-- cancelamento chega primeiro (PENDING):"
post '{"eventId":"d6-002","type":"ORDER_CANCELLED","occurredAt":"2026-05-28T10:05:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D6-ML-1","sku":"ABC-6","quantity":2}'
echo "-- pedido chega depois (PROCESSED + reprocessa a pendencia):"
post '{"eventId":"d6-003","type":"ORDER_CREATED","occurredAt":"2026-05-28T10:10:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D6-ML-1","sku":"ABC-6","quantity":2}'
get_stock "ABC-6"
echo "-> GET /events?status=PENDING (deve estar vazio):"
curl -s "$BASE/events?status=PENDING" | PP

# ------------------------------------------------------------
title "Cenario 7 - Concorrencia REAL no mesmo SKU (estoque 1, dois pedidos simultaneos) [sku ABC-7]"
post '{"eventId":"d7-001","type":"STOCK_ADJUSTED","occurredAt":"2026-05-28T10:00:00Z","accountId":"'$ACCOUNT'","sku":"ABC-7","available":1,"reason":"init"}'
echo "-- disparando 2 ORDER_CREATED em paralelo (qty=1 cada)..."
curl -s -X POST "$BASE/events" -H 'Content-Type: application/json' \
  -d '{"eventId":"d7-002","type":"ORDER_CREATED","occurredAt":"2026-05-28T10:05:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D7-ML-A","sku":"ABC-7","quantity":1}' > /tmp/d7a.json &
curl -s -X POST "$BASE/events" -H 'Content-Type: application/json' \
  -d '{"eventId":"d7-003","type":"ORDER_CREATED","occurredAt":"2026-05-28T10:05:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D7-ML-B","sku":"ABC-7","quantity":1}' > /tmp/d7b.json &
wait
echo "-- resultado A:"; PP < /tmp/d7a.json
echo "-- resultado B:"; PP < /tmp/d7b.json
echo "(esperado: um PROCESSED e um INCONSISTENT)"
get_stock "ABC-7"
echo "(esperado: available = 0, NUNCA negativo)"

# ------------------------------------------------------------
title "Cenario 8 - Recomposicao do marketplace + cancelamento (sem dupla recomposicao, saldo 10) [sku ABC-8]"
post '{"eventId":"d8-001","type":"STOCK_ADJUSTED","occurredAt":"2026-05-28T10:00:00Z","accountId":"'$ACCOUNT'","sku":"ABC-8","available":10,"reason":"init"}'
post '{"eventId":"d8-002","type":"ORDER_CREATED","occurredAt":"2026-05-28T10:05:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D8-ML-1","sku":"ABC-8","quantity":2}'
echo "-- marketplace recompôs o estoque (PROCESSED, +2 -> 10):"
post '{"eventId":"d8-003","type":"MARKETPLACE_STOCK_RESTORED","occurredAt":"2026-05-28T10:10:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D8-ML-1","sku":"ABC-8","quantity":2}'
echo "-- cancelamento do mesmo pedido (IGNORED, mesma chave de reversao):"
post '{"eventId":"d8-004","type":"ORDER_CANCELLED","occurredAt":"2026-05-28T10:15:00Z","marketplace":"'$MK'","accountId":"'$ACCOUNT'","externalOrderId":"D8-ML-1","sku":"ABC-8","quantity":2}'
get_stock "ABC-8"

title "Fim. Dica: GET $BASE/inconsistencies lista os eventos INCONSISTENT (ex.: o pedido recusado do cenario 7)."
