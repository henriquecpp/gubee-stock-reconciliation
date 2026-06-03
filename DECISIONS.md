# Decisões técnicas

## Como entendi o problema

O serviço precisa manter um saldo de estoque confiável e conseguir explicar como ele chegou no valor atual. Tratei isso como reconciliação: cada evento que chega por REST é salvo, o saldo é recalculado quando faz sentido, e tudo fica registrado num histórico de auditoria.

A regra que organiza o resto é simples: só evento aplicável mexe no saldo. Duplicado, pendente ou inconsistente fica salvo para auditoria, mas não muda o número.

## Fonte da verdade

A fonte da verdade é o saldo reconciliado na Gubee, no PostgreSQL, por `accountId` + `sku`.

O marketplace não manda no saldo da conta. Eventos como `MARKETPLACE_STOCK_RESTORED` são sinais que podem recompor estoque, mas passam pelas mesmas regras de deduplicação e auditoria antes de afetar qualquer coisa.

## Por que PostgreSQL e não Mongo

O desafio deixa o banco em aberto, desde que justificado. O problema principal aqui é manter o estoque certo quando vários eventos acontecem ao mesmo tempo, e é nisso que um banco relacional ajuda:

- Transação por evento, atualizando saldo, evento e auditoria de uma vez só. Ou aplica tudo, ou nada.
- Constraint única em `event_id` e `logical_key` resolvendo idempotência e duplicidade lógica no próprio banco, mesmo com várias instâncias rodando.
- `SELECT ... FOR UPDATE` colocando em fila as alterações do mesmo SKU, sem precisar de coordenação por fora.
- `check (available >= 0)` como última proteção contra saldo negativo.

Num banco de documentos eu teria que reconstruir essas garantias na mão, dentro da aplicação. Não compensa neste caso.

## Chave de estoque

O saldo é por `accountId` + `sku`. Isso encaixa com o endpoint pedido (`GET /stocks/{accountId}/{sku}`) e mantém o estoque de contas diferentes separado, mesmo quando o SKU é o mesmo.

O marketplace continua no evento e no histórico. Em pedidos ele também entra na chave lógica da operação, porque o mesmo `externalOrderId` pode aparecer em marketplaces diferentes.

## Idempotência por eventId

`event_id` tem constraint única em `received_events`. Se o mesmo `eventId` voltar, a resposta é `IGNORED` e nada mais acontece.

A verificação é uma leitura seguida de uma escrita, e isso não é atômico. Se duas requisições com o mesmo `eventId` chegarem ao mesmo tempo (ou em duas instâncias), as duas podem passar pela leitura antes de qualquer commit. Quem garante que a alteração não é aplicada duas vezes é a constraint: o segundo insert falha.

O que melhorei foi o que o cliente recebe nesse caso. No Postgres, o segundo insert espera a primeira transação terminar e aí recebe o erro de chave duplicada. O `EventController` pega essa exceção e processa o evento de novo, numa transação nova. Como o primeiro já está salvo, esse segundo processamento cai no caminho de duplicata e responde `IGNORED`. Se mesmo assim falhar, o `ApiExceptionHandler` devolve `409 Conflict` no lugar de um 500. A mesma ideia vale para a chave de duplicidade lógica.

## Duplicidade lógica

Eventos com `eventId` diferente ainda podem ser a mesma operação. Para isso uso duas chaves lógicas:

- `order-created:{marketplace}:{accountId}:{externalOrderId}:{sku}`
- `order-reversal:{marketplace}:{accountId}:{externalOrderId}:{sku}`

`ORDER_CANCELLED` e `MARKETPLACE_STOCK_RESTORED` usam a mesma chave de reversão de propósito. Assim, se o marketplace já recompôs o estoque e depois chega o cancelamento do mesmo pedido, a segunda recomposição é ignorada. É o cenário 8 do desafio.

`STOCK_ADJUSTED` fica de fora e conta só com o `eventId`. Dois ajustes manuais podem ter o mesmo valor e ainda assim serem decisões diferentes, então não dá para tratar como duplicata.

## Eventos fora de ordem

Quando uma reversão chega antes do `ORDER_CREATED`, ela fica `PENDING` e não toca no saldo. Quando o `ORDER_CREATED` correspondente é processado, o serviço reprocessa a reversão pendente na mesma transação e marca como `PROCESSED`. O efeito final (a baixa do pedido e logo a recomposição) é zero, então o saldo volta ao que era.

`ORDER_CREATED` sem estoque inicial ou com saldo insuficiente vira `INCONSISTENT` e não gera saldo negativo.

Fora do par cancelamento/criação, não tento reordenar nada por `occurredAt`: os eventos são aplicados na ordem em que chegam. Um `STOCK_ADJUSTED` antigo que chega atrasado sobrescreve o saldo atual. Cobrir todos os casos de atraso exigiria controlar versão por `occurredAt`, e isso ficou de fora pelo prazo.

## Quantidade na reversão

A reversão recompõe o saldo usando a `quantity` do próprio evento de reversão, e não a do `ORDER_CREATED` original.

Estou assumindo que o evento de reversão é confiável e traz a mesma quantidade do pedido. É uma simplificação: se um cancelamento chegar com quantidade diferente da criação, o saldo fica errado e o sistema não percebe. Em produção eu compararia com a quantidade do `ORDER_CREATED` já salvo, ou marcaria a diferença como inconsistência. Deixei simples porque os eventos do desafio sempre batem.

## Concorrência

Eventos que mexem no mesmo saldo passam por lock pessimista (`PESSIMISTIC_WRITE`) na linha de `stock_balances`. Isso coloca em fila as alterações de um mesmo `accountId` + `sku`.

Além disso, a tabela tem `check (available >= 0)` e a regra de negócio confere se há saldo antes de baixar. Dois pedidos ao mesmo tempo não derrubam o estoque abaixo de zero (cenário 7): o segundo vira `INCONSISTENT`.

A entidade ainda tem `@Version`, que é lock otimista. Na prática o lock pessimista já resolve, mas o `@Version` protege o caso de alguma escrita futura escapar do caminho com lock.

## Múltiplas instâncias

Com várias instâncias, a consistência vem toda do Postgres compartilhado: `event_id` único cuida da idempotência, `logical_key` único cuida da duplicidade lógica, e o lock pessimista coloca em fila as alterações do mesmo SKU. O Kafka entra só como notificação depois do commit, nunca para coordenar nada.

## Kafka

A entrada é REST e o processamento é síncrono no `POST /events`. O cliente recebe o status na hora (`PROCESSED`, `IGNORED`, `PENDING` ou `INCONSISTENT`), o que deixa o comportamento fácil de demonstrar e auditar. O custo é que a resposta ao cliente fica presa à escrita no banco. Uma versão assíncrona com fila daria mais vazão, mas precisaria de um endpoint separado para consultar o status do evento. Não valia a pena no escopo do desafio.

Kafka aparece como saída: depois do commit, a aplicação publica uma notificação no tópico `stock-reconciliation.events`. Essa publicação roda depois do commit e, se falhar, só é registrada no log, sem desfazer o saldo. Em produção eu trocaria por um outbox transacional, para garantir a entrega mesmo se o broker estiver fora no momento do commit.

## Auditoria

Todo `eventId` novo gera uma linha em `received_events`. Uma repetição do mesmo `eventId` responde `IGNORED` apontando para o registro original e não cria linha nova, senão quebraria a constraint de idempotência. Os eventos que chegam ao fluxo de negócio também geram `stock_audit_entries` com tipo, status, delta aplicado, saldo depois do evento (quando há saldo), mensagem e as datas de ocorrência e de registro. Com isso dá para reconstruir por que o saldo está no valor que está.

Um detalhe: a duplicata pura por `eventId` não gera entrada nova de auditoria (a duplicidade lógica gera). Foi escolha para não encher o histórico de tentativas repetidas iguais. Se rastrear essas tentativas virasse requisito, eu colocaria numa tabela separada de eventos recebidos e descartados.

## Trade-offs e simplificações

- Não fiz event sourcing nem recálculo do saldo do zero.
- Não fiz outbox transacional para o Kafka.
- A reversão confia na `quantity` do próprio evento (ver acima).
- Evento `INCONSISTENT` não é reprocessado sozinho depois.
- Não tem autenticação, autorização nem separação de tenant.
- O histórico vem ordenado por `occurredAt` e `recordedAt`, mas não corrige todo cenário de evento atrasado.

## O que eu faria diferente em produção

- Outbox transacional com consumidor dedicado para o Kafka.
- Comparar a quantidade da reversão com a do `ORDER_CREATED` salvo.
- Métricas de eventos por status, tracing e alertas.
- Um endpoint para reprocessar pendentes e inconsistentes na mão.
- Política de retenção e particionamento das tabelas de auditoria.
- Versão de contrato nos eventos REST.
- Teste de carga para concorrência por SKU e validação com várias instâncias de verdade.
