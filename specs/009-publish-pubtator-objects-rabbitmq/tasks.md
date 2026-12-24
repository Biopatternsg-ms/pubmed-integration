# Tasks: Publish PubTator Knowledge Base Objects Directly to Message Queue

**Input**: Design documents from `/specs/009-publish-pubtator-objects-rabbitmq/`
**Prerequisites**: `plan.md` (required), `spec.md` (required for user stories), `research.md`, `data-model.md`, `contracts/rabbitmq-pubtator-objects.md`, `quickstart.md`

**Tests**: Unit tests are explicitly required by the feature specification, verification criteria, and `quickstart.md` and are included within their respective user story phases.

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: Which user story this task belongs to (`[US1]`, `[US2]`, `[US3]`, `[US4]`)
- Exact file paths are included in every task description

---

## Phase 1: Setup (Shared Configuration)

**Purpose**: Configure the outgoing SmallRye RabbitMQ channel and test profile broker isolation.

- [X] T001 Add outgoing RabbitMQ channel `pubtator-objects-out` (`connector=smallrye-rabbitmq`, `host=${rabbitmq-host}`, `port=${rabbitmq-port}`, `username=${rabbitmq-username}`, `password=${rabbitmq-password}`, `exchange.name=exchange-pubtator-objects`, `exchange.durable=true`, `default-routing-key=pubtator-objects-queue`) and `%test.quarkus.rabbitmq.devservices.enabled=false` in `src/main/resources/application.properties`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Create the pure domain outbound messaging port and immutable message record DTO required before user story implementation.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T002 [P] Create pure domain outbound port `PubtatorObjectQueuePublisher` declaring `void publish(PubtatorResult.KbObjectItem item)` with zero framework imports and Apache 2.0 header in `src/main/java/com/biopatternsg/domain/ports/out/messaging/PubtatorObjectQueuePublisher.java`
- [X] T003 [P] Create immutable Java record `PubtatorObjectMessage(String name, List<String> biotypes, List<String> synonyms)` with compact constructor defaulting `null` lists to `List.of()` and filtering out `null` elements via `.stream().filter(Objects::nonNull).toList()` in `src/main/java/com/biopatternsg/infrastructure/adapters/dtos/PubtatorObjectMessage.java`

**Checkpoint**: Foundation ready — user story implementation can now begin.

---

## Phase 3: User Story 2 - Normalize and Validate Each Biological Object Before Publishing (Priority: P1)

**Goal**: Convert raw `PubtatorResult.KbObjectItem` entries into normalized, deduplicated `PubtatorObjectMessage` payloads while discarding `null` or blank-name entries.

**Independent Test**: Run `./mvnw test -Dtest=BiologicalObjectsMapperTest` and verify `@PREFIX_SUFFIX` extraction, plain-name trimming, biotype uppercasing/deduplication (`[]` when empty), synonym trimming/deduplication with `[name]` fallback, and `null`/blank filtering.

### Implementation & Tests for User Story 2

- [X] T004 [US2] Update `BiologicalObjectsMapper` to add/rename `kbObjectItemToPubtatorMessage(PubtatorResult.KbObjectItem item)` (and list helper if needed) returning `PubtatorObjectMessage` while preserving `BiologicalTermNormalizer.normalize(...)`, `@PREFIX_SUFFIX` handling, uppercased deduplicated `biotypes`, trimmed deduplicated `synonyms` defaulting to `[cleanName]`, and returning `null` for `null` or blank normalized names in `src/main/java/com/biopatternsg/infrastructure/mapper/BiologicalObjectsMapper.java`
- [X] T005 [P] [US2] Update unit tests to validate `PubtatorObjectMessage` normalization rules (`@PREFIX_SUFFIX`, plain names, empty/blank synonyms fallback to `[name]`, biotype uppercasing/deduplication, `[]` when no biotypes, and `null`/blank filtering) in `src/test/java/com/biopatternsg/infrastructure/mapper/BiologicalObjectsMapperTest.java`

**Checkpoint**: Normalization and validation of biological objects into `PubtatorObjectMessage` is complete and independently verified.

---

## Phase 4: User Story 1 - Publish Freshly Extracted Biological Objects Directly to the Queue (Priority: P1) 🎯 MVP

**Goal**: Publish each normalized biological object from freshly generated (cache-miss) publication Knowledge Bases directly to RabbitMQ (`exchange-pubtator-objects` / `pubtator-objects-queue`) while skipping cache-hit publications.

**Independent Test**: Run `./mvnw test -Dtest=RabbitMqPubtatorObjectsPublisherAdapterTest,GenerateKbForPipelineUseCaseTest` and verify one `PubtatorObjectMessage` per valid object is sent synchronously via `emitter.send(message).toCompletableFuture().join()` on cache miss and zero messages are sent on cache hit.

### Implementation & Tests for User Story 1

- [X] T006 [US1] Create `@ApplicationScoped` outbound messaging adapter `RabbitMqPubtatorObjectsPublisherAdapter` implementing `PubtatorObjectQueuePublisher` with constructor-injected `@Channel("pubtator-objects-out") @OnOverflow(OnOverflow.Strategy.UNBOUNDED_BUFFER) Emitter<PubtatorObjectMessage>`, mapping via `BiologicalObjectsMapper.kbObjectItemToPubtatorMessage(item)`, returning early on `null`, publishing synchronously via `emitter.send(message).toCompletableFuture().join()`, and logging sanitized errors (`LogSanitizer.sanitize(...)`) before rethrowing in `src/main/java/com/biopatternsg/infrastructure/adapters/out/messaging/RabbitMqPubtatorObjectsPublisherAdapter.java`
- [X] T007 [US1] Replace `void upsertPubtatorObjects(List<PubtatorResult.KbObjectItem> objects)` with `int publishPubtatorObjects(List<PubtatorResult.KbObjectItem> objects)` in `src/main/java/com/biopatternsg/application/services/BiologicalObjectsService.java`
- [X] T008 [US1] Inject `PubtatorObjectQueuePublisher` via constructor in `BiologicalObjectsServiceImpl` and implement `int publishPubtatorObjects(List<PubtatorResult.KbObjectItem> objects)` guarding `null`/empty lists (returning `0`), skipping `null` or blank/blank-normalized-name items, publishing each valid item, and returning `enqueued` count in `src/main/java/com/biopatternsg/application/services/impl/BiologicalObjectsServiceImpl.java`
- [X] T009 [US1] Update `dispatchPubtatorBiologicalObjects(pmid, objects)` to call `biologicalObjectsService.publishPubtatorObjects(objects)` while preserving the exact `!pubtatorResult.hasKnowledgeBase()` cache-miss trigger in `resolveKnowledgeBase(...)` in `src/main/java/com/biopatternsg/application/usecase/GenerateKbForPipelineUseCase.java`
- [X] T010 [P] [US1] Create unit tests verifying valid `KbObjectItem` mapping and synchronous `emitter.send(message).toCompletableFuture().join()`, early return without sending on `null`/blank items, and sanitized error logging + rethrow on broker failure in `src/test/java/com/biopatternsg/infrastructure/adapters/out/messaging/RabbitMqPubtatorObjectsPublisherAdapterTest.java`

**Checkpoint**: User Stories 2 and 1 (MVP) are complete — freshly extracted biological objects are normalized and published directly to RabbitMQ.

---

## Phase 5: User Story 3 - Isolate Publishing Failures and Track Delivery Outcomes (Priority: P2)

**Goal**: Ensure per-item fault isolation, accurate `received`/`enqueued`/`skipped`/`failed` summary logging, pipeline-level non-blocking fault isolation, and CWE-117 log sanitization across all publishing paths.

**Independent Test**: Run `./mvnw test -Dtest=BiologicalObjectsServiceImplTest,GenerateKbForPipelineUseCaseTest` simulating single-item publish failures and full broker outages, confirming remaining items still publish, `enqueued` count is accurate, and `BUILD_KNOWLEDGE_BASE` completes without error.

### Implementation & Tests for User Story 3

- [X] T011 [US3] Verify and finalize per-item `try/catch` fault isolation, sanitized error logging (`LogSanitizer.sanitize(...)`), and sanitized summary log (`received={}, enqueued={}, skipped={}, failed={}`) in `src/main/java/com/biopatternsg/application/services/impl/BiologicalObjectsServiceImpl.java`, and confirm non-blocking sanitized error handling in `src/main/java/com/biopatternsg/application/usecase/GenerateKbForPipelineUseCase.java`
- [X] T012 [P] [US3] Update unit tests for `BiologicalObjectsServiceImpl` covering `null`/empty lists returning `0`, mixed valid/skipped/failed items proving per-item fault isolation and accurate `enqueued` counts, and existing catalog read delegation in `src/test/java/com/biopatternsg/application/services/impl/BiologicalObjectsServiceImplTest.java`
- [X] T013 [P] [US3] Update unit tests for `GenerateKbForPipelineUseCase` verifying cache-miss PMIDs invoke `publishPubtatorObjects(...)`, cache-hit PMIDs (`hasKnowledgeBase() == true`) never invoke `publishPubtatorObjects(...)`, and publish failures do not abort the PMID or fail `BUILD_KNOWLEDGE_BASE` in `src/test/java/com/biopatternsg/application/usecase/GenerateKbForPipelineUseCaseTest.java`

**Checkpoint**: Fault isolation, summary accounting, and log sanitization are verified across service and use case layers.

---

## Phase 6: User Story 4 - Remove Obsolete Synchronous Catalog Write Path While Preserving Catalog Reads (Priority: P2)

**Goal**: Remove the legacy HTTP `POST /biological-object/pubtator` dispatch path and obsolete DTO while keeping all existing biological object read/query methods intact.

**Independent Test**: Run `grep -rn "biological-object/pubtator\|upsertPubtatorObjects\|PubtatorBiologicalObjectRequest" src/` (expect 0 matches) and `./mvnw test -Dtest=QueryBiologicalObjectsImplTest` (all read query tests pass).

### Implementation & Tests for User Story 4

- [X] T014 [P] [US4] Remove `@POST @Path("biological-object/pubtator") void upsertPubtatorObjects(...)` and unused imports from `src/main/java/com/biopatternsg/infrastructure/clients/internal/BiologicalObjectsHttpClient.java` while keeping all existing read endpoints intact
- [X] T015 [P] [US4] Remove `upsertPubtatorObjects(...)` and unused imports from `src/main/java/com/biopatternsg/infrastructure/internal_services/QueryBiologicalObjects.java` and `src/main/java/com/biopatternsg/infrastructure/internal_services/impl/QueryBiologicalObjectsImpl.java` while keeping all existing read methods intact
- [X] T016 [P] [US4] Remove `upsertPubtatorObjects(...)` and unused imports from `src/main/java/com/biopatternsg/domain/ports/out/external_repositories/BiologicalObjectsRepository.java` and `src/main/java/com/biopatternsg/infrastructure/adapters/out/BiologicalObjectsRepositoryAdapter.java` while keeping all existing read methods intact
- [X] T017 [US4] Delete obsolete HTTP DTO `src/main/java/com/biopatternsg/infrastructure/adapters/dtos/PubtatorBiologicalObjectRequest.java` (depends on T004, T014, T015)
- [X] T018 [US4] Remove obsolete `upsertPubtatorObjects` tests while preserving all catalog read query unit tests in `src/test/java/com/biopatternsg/infrastructure/internal_services/impl/QueryBiologicalObjectsImplTest.java` (depends on T015)

**Checkpoint**: Zero HTTP write calls to `POST /biological-object/pubtator` remain; all catalog read paths pass.

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: Synchronize architecture/use-case documentation and run all compilation, ArchUnit, documentation governance, and unit test quality gates.

- [X] T019 [P] Update contracts, execution flow, Mermaid `sequenceDiagram`, and failure scenarios for direct RabbitMQ publishing (`publishPubtatorObjects` / `PubtatorObjectQueuePublisher`) in `.agents/use_cases/GenerateKbForPipelineUseCase.md`
- [X] T020 [P] Update Sections 5 and 7 to document outgoing channel `pubtator-objects-out` (`exchange-pubtator-objects` / `pubtator-objects-queue`) and removal of `POST /biological-object/pubtator` in `.agents/architecture.md`
- [X] T021 Run all validation gates from `specs/009-publish-pubtator-objects-rabbitmq/quickstart.md`: `./mvnw clean compile`, `./mvnw test -Dtest=ArchitectureLayerTest,DocumentationGovernanceTest`, grep verification for zero remaining references to `biological-object/pubtator`, `upsertPubtatorObjects`, or `PubtatorBiologicalObjectRequest` in `src/`, and full `./mvnw test`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)**: No dependencies — starts immediately.
- **Phase 2 (Foundational)**: Depends on Phase 1 (or can run in parallel with T001) — BLOCKS all user stories.
- **Phase 3 (US2 - Normalization, P1)**: Depends on Phase 2 (`T003` `PubtatorObjectMessage`).
- **Phase 4 (US1 - Direct Publishing, P1 🎯 MVP)**: Depends on Phase 2 (`T002`, `T003`) and Phase 3 (`T004` `BiologicalObjectsMapper`).
- **Phase 5 (US3 - Fault Isolation & Metrics, P2)**: Depends on Phase 4 (`T008`, `T009`).
- **Phase 6 (US4 - Legacy HTTP Cleanup, P2)**: Depends on Phase 3 (`T004`) and Phase 4 (`T007`, `T008`) so no active code references `upsertPubtatorObjects` or `PubtatorBiologicalObjectRequest`.
- **Phase 7 (Polish & Governance)**: Depends on Phases 1–6 completion.

### Parallel Opportunities

- **Phase 2**: `T002` and `T003` touch separate new files and run in parallel.
- **Phase 5**: `T012` and `T013` modify separate test files and run in parallel after `T011`.
- **Phase 6**: `T014`, `T015`, and `T016` modify separate client/service/repository files and run in parallel before `T017` and `T018`.
- **Phase 7**: `T019` and `T020` modify separate documentation files and run in parallel before `T021`.

---

## Parallel Example: Phase 6 (User Story 4 Cleanup)

```text
# Remove obsolete HTTP upsert across client, internal service, and repository in parallel:
T014: Remove upsertPubtatorObjects from BiologicalObjectsHttpClient.java
T015: Remove upsertPubtatorObjects from QueryBiologicalObjects.java & QueryBiologicalObjectsImpl.java
T016: Remove upsertPubtatorObjects from BiologicalObjectsRepository.java & BiologicalObjectsRepositoryAdapter.java

# Then finalize deletion and test cleanup:
T017: Delete PubtatorBiologicalObjectRequest.java
T018: Update QueryBiologicalObjectsImplTest.java
```

---

## Implementation Strategy

### MVP First (Phases 1–4: US2 + US1)

1. Complete Phase 1 (RabbitMQ channel config) and Phase 2 (domain port + `PubtatorObjectMessage` DTO).
2. Complete Phase 3 (US2: `BiologicalObjectsMapper` + unit tests).
3. Complete Phase 4 (US1: `RabbitMqPubtatorObjectsPublisherAdapter`, `BiologicalObjectsService`, `GenerateKbForPipelineUseCase`, adapter unit tests).
4. **STOP and VALIDATE**: Direct RabbitMQ publishing on cache miss works end-to-end.

### Full Incremental Delivery (Phases 5–7)

5. Complete Phase 5 (US3: fault isolation verification, summary logging, service & use case tests).
6. Complete Phase 6 (US4: remove obsolete HTTP `POST /biological-object/pubtator` path and `PubtatorBiologicalObjectRequest`).
7. Complete Phase 7 (documentation sync + `./mvnw clean compile`, ArchUnit/governance tests, grep check, full `./mvnw test`).
