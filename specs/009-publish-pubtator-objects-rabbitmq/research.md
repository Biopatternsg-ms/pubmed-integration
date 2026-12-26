# Phase 0 Research: Publish PubTator Knowledge Base Objects Directly to Message Queue

**Feature**: `009-publish-pubtator-objects-rabbitmq`
**Date**: 2026-12-24

## 1. Outgoing RabbitMQ Channel Configuration & Test Isolation

- **Decision**: Configure SmallRye Reactive Messaging outgoing channel `pubtator-objects-out` in `src/main/resources/application.properties` reusing existing `${rabbitmq-host}`, `${rabbitmq-port}`, `${rabbitmq-username}`, and `${rabbitmq-password}` properties, targeting durable exchange `exchange-pubtator-objects` with `default-routing-key=pubtator-objects-queue`. Add `%test.quarkus.rabbitmq.devservices.enabled=false` so unit tests run cleanly without starting a Docker/RabbitMQ DevService container.
- **Rationale**: Matches the exact broker topology expected by `search-biological-objects`'s `PubtatorObjectQueueConsumer` (`@Incoming("pubtator-objects-in")`, `exchange-pubtator-objects` → `pubtator-objects-queue`) and reuses the existing RabbitMQ connector already active for `ncbi-out` and `pubtator-out`.
- **Alternatives considered**:
  - Using `routing.key` instead of `default-routing-key`: `smallrye-rabbitmq` uses `default-routing-key` for outgoing channels without per-message routing metadata; explicitly setting `exchange.durable=true` and `default-routing-key=pubtator-objects-queue` guarantees broker compatibility with the consumer.
  - Creating a separate `src/test/resources/application.properties`: Keeping `%test.quarkus.rabbitmq.devservices.enabled=false` in `src/main/resources/application.properties` follows Quarkus profile conventions and avoids duplicating config files when no `src/test/resources` directory exists.

## 2. Synchronous Per-Item Broker Acknowledgment & Overflow Strategy

- **Decision**: Inject `@Channel("pubtator-objects-out") @OnOverflow(OnOverflow.Strategy.UNBOUNDED_BUFFER) Emitter<PubtatorObjectMessage> emitter` via constructor injection in `RabbitMqPubtatorObjectsPublisherAdapter` and send each message synchronously via `emitter.send(message).toCompletableFuture().join()`.
- **Rationale**:
  - Joining the `CompletionStage` ensures broker confirmation before counting an item as `enqueued`, and surfaces broker failures immediately so `BiologicalObjectsServiceImpl` can accurately increment `failed` without aborting remaining items.
  - Because `GenerateKbForPipelineUseCase` processes PMIDs concurrently via `allPmids.parallelStream()`, `@OnOverflow(OnOverflow.Strategy.UNBOUNDED_BUFFER)` (consistent with `PubtatorQueueSenderRabbitAdapter`) prevents spurious backpressure overflow exceptions when multiple PMID threads publish simultaneously.
- **Alternatives considered**:
  - Fire-and-forget `emitter.send(message)` without `.join()`: Rejected because broker send failures would be asynchronous and unobservable to the per-item `try/catch`, making `enqueued` vs `failed` metrics inaccurate.
  - Batching multiple objects into a single RabbitMQ message: Rejected because the synchronized contract with `search-biological-objects` (`PubtatorObjectQueueConsumer#consume(JsonObject)`) strictly requires one `PubtatorObjectMessage` per delivery (`max-inflight-messages=1`).

## 3. Application Service Placement for Publish Orchestration

- **Decision**: Extend the existing `BiologicalObjectsService` / `BiologicalObjectsServiceImpl` by replacing `void upsertPubtatorObjects(List<PubtatorResult.KbObjectItem>)` with `int publishPubtatorObjects(List<PubtatorResult.KbObjectItem>)` and constructor-injecting `PubtatorObjectQueuePublisher` alongside `BiologicalObjectsRepository`.
- **Rationale**:
  - `GenerateKbForPipelineUseCase` already injects `BiologicalObjectsService` (8 constructor dependencies); replacing the method in place keeps the use case lean and avoids introducing an additional service class and constructor parameter.
  - `BiologicalObjectsServiceImpl` remains purely in `application.*`, depending only on domain outbound ports (`BiologicalObjectsRepository` and `PubtatorObjectQueuePublisher`), fully compliant with `ArchitectureLayerTest`.
- **Alternatives considered**:
  - Introducing a new `PubtatorObjectsPublishService` interface + `PubtatorObjectsPublishServiceImpl`: Valid alternative, but adds extra boilerplate and increases `GenerateKbForPipelineUseCase`'s dependency count without adding architectural separation since `BiologicalObjectsService` already owns biological object coordination.

## 4. Pre-Publish Validation & Per-Item Fault Isolation

- **Decision**: In `BiologicalObjectsServiceImpl#publishPubtatorObjects`, guard against `null` or empty lists (return `0`), iterate each `PubtatorResult.KbObjectItem`, check for `null` or blank `name` (and normalized blank name via `BiologicalTermNormalizer.normalize(item.name())`) to increment `skipped`, wrap `pubtatorObjectQueuePublisher.publish(item)` in a per-item `try/catch` to increment `enqueued` or `failed` (logging sanitized error details), and log a sanitized summary `received={}, enqueued={}, skipped={}, failed={}`.
- **Rationale**: Checking `item == null || item.name() == null || item.name().isBlank()` plus normalized term blankness (e.g., `"@CHEMICAL_   "`) in the service guarantees that invalid items are accurately counted as `skipped` rather than falsely counted as `enqueued` when the adapter's mapper returns `null`. The adapter still defensively returns early if `BiologicalObjectsMapper.kbObjectItemToPubtatorMessage(item)` returns `null`.
- **Alternatives considered**:
  - Relying solely on the adapter returning early for invalid items: Rejected because `publish(...)` returns `void`, so the service would mistakenly count a blank-after-normalization item as `enqueued` instead of `skipped`.

## 5. Cleanup of Obsolete HTTP Upsert Path & Governance Compliance

- **Decision**: Remove `upsertPubtatorObjects(...)` from `BiologicalObjectsHttpClient`, `QueryBiologicalObjects`, `QueryBiologicalObjectsImpl`, `BiologicalObjectsRepository`, and `BiologicalObjectsRepositoryAdapter`, and delete `PubtatorBiologicalObjectRequest.java`. Keep all three existing read methods (`biologicalObjectsByPipelineAndLevel`, `biologicalObjectFatherBrothersAndSons`, `expertObjectsByPipelineAndLevel`) intact. Update `.agents/use_cases/GenerateKbForPipelineUseCase.md` and `.agents/architecture.md` to satisfy `DocumentationGovernanceTest`.
- **Rationale**: Eliminates dead code and guarantees zero HTTP calls to `POST /biological-object/pubtator` remain anywhere in `pubmed-integration`, while preserving full backward compatibility for all catalog query use cases.
- **Alternatives considered**:
  - Deprecating instead of removing the HTTP upsert method: Rejected because the requirement explicitly mandates removing the obsolete HTTP dispatch path and verifying no HTTP call to `POST /biological-object/pubtator` remains.
