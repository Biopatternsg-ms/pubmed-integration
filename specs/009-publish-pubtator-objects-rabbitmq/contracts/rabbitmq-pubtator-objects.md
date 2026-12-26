# Messaging & Integration Contracts: PubTator Biological Objects Publishing

**Feature**: `009-publish-pubtator-objects-rabbitmq`
**Date**: 2026-12-24

## 1. Outgoing RabbitMQ Contract (Producer → Broker → `search-biological-objects`)

### Broker Topology
| Property | Value |
|---|---|
| Connector | `smallrye-rabbitmq` |
| Outgoing Channel | `pubtator-objects-out` |
| Exchange Name | `exchange-pubtator-objects` |
| Exchange Durable | `true` |
| Default Routing Key | `pubtator-objects-queue` |
| Target Queue (consumer-bound) | `pubtator-objects-queue` (`durable = true`) |
| Delivery Granularity | 1 message per normalized biological object |

### Configuration (`src/main/resources/application.properties`)
```properties
# PubTator Biological Objects Producer channel
mp.messaging.outgoing.pubtator-objects-out.connector=smallrye-rabbitmq
mp.messaging.outgoing.pubtator-objects-out.host=${rabbitmq-host}
mp.messaging.outgoing.pubtator-objects-out.port=${rabbitmq-port}
mp.messaging.outgoing.pubtator-objects-out.username=${rabbitmq-username}
mp.messaging.outgoing.pubtator-objects-out.password=${rabbitmq-password}
mp.messaging.outgoing.pubtator-objects-out.exchange.name=exchange-pubtator-objects
mp.messaging.outgoing.pubtator-objects-out.exchange.durable=true
mp.messaging.outgoing.pubtator-objects-out.default-routing-key=pubtator-objects-queue

# Test profile isolation
%test.quarkus.rabbitmq.devservices.enabled=false
```

### JSON Message Schema (`PubtatorObjectMessage`)
```json
{
  "name": "CYP7A1",
  "biotypes": ["GENE", "PROTEIN"],
  "synonyms": ["CYP7A1", "CP7A"]
}
```

| Field | JSON Type | Required | Constraints |
|---|---|---|---|
| `name` | `string` | Yes | Non-blank, normalized via `BiologicalTermNormalizer` |
| `biotypes` | `array<string>` | Yes | Non-null, trimmed, deduplicated, uppercased (`[]` if none) |
| `synonyms` | `array<string>` | Yes | Non-null, trimmed, deduplicated (defaults to `[name]` when empty or when `@PREFIX_` was stripped) |

## 2. Internal Domain & Application Contracts

### Domain Outbound Port
- **Interface**: `com.biopatternsg.domain.ports.out.messaging.PubtatorObjectQueuePublisher`
- **Method**: `void publish(PubtatorResult.KbObjectItem item)`
- **Behavior**: Maps `item` to `PubtatorObjectMessage`; returns early without publishing if mapping yields `null`; publishes synchronously via `emitter.send(message).toCompletableFuture().join()`; logs sanitized error and rethrows on broker failure.

### Application Service Method
- **Interface**: `com.biopatternsg.application.services.BiologicalObjectsService`
- **Method**: `int publishPubtatorObjects(List<PubtatorResult.KbObjectItem> objects)`
- **Behavior**:
  - Returns `0` immediately for `null` or empty list.
  - Iterates items, skips `null` or blank-name items (`skipped`), publishes each valid item with per-item fault isolation (`enqueued` vs `failed`).
  - Logs sanitized summary: `received={}, enqueued={}, skipped={}, failed={}`.
  - Returns `enqueued` count.

## 3. Removed Legacy HTTP Contract

The following synchronous write endpoint call is **removed** from `BiologicalObjectsHttpClient` and its internal/repository layers:
- `POST /biological-object/pubtator` (`void upsertPubtatorObjects(List<PubtatorBiologicalObjectRequest> requests)`)

## 4. Preserved HTTP Read Contracts (`BiologicalObjectsHttpClient`)

All existing biological object lookup endpoints remain unchanged:
- `POST biological-object/name-and-synonyms` (`biologicalObjectsByPipelineAndLevel`)
- `POST biological-object/father-brothers-and-sons` (`biologicalObjectFatherBrothersAndSons`)
- `POST biological-object/get-expert-objects` (`expertObjectsByPipelineAndLevel`)

## 5. Deployment Contract

1. Deploy `pubmed-integration` **first** so normalized `PubtatorObjectMessage` payloads flow directly to `exchange-pubtator-objects`.
2. Deploy `search-biological-objects` (removing `POST /biological-object/pubtator`) **second**.
