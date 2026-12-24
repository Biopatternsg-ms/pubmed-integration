---

description: "Actionable task list for syncing PubTator KB objects to search-biological-objects"
---

# Tasks: Sync PubTator Knowledge Base Objects to Biological Objects Catalog

**Input**: Design documents from `/specs/008-sync-pubtator-kb-objects/`

**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/biological-objects-pubtator-upsert.md`, `quickstart.md`

**Tests**: Unit tests are explicitly required by the feature specification and constitution quality gates (`GenerateKbForPipelineUseCaseTest`, `BiologicalObjectsMapperTest`, `BiologicalObjectsServiceImplTest`, `QueryBiologicalObjectsImplTest`, `ArchitectureLayerTest`, `DocumentationGovernanceTest`).

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (`US1`, `US2`, `US3`)
- Include exact file paths in descriptions

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Confirm baseline environment, configuration, and build health before editing code.

- [X] T001 Verify `biological-objects-api/mp-rest/url` configuration in `src/main/resources/application.properties` and confirm clean baseline compilation with `./mvnw clean compile`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core hexagonal port signatures, outbound DTO record, and REST client endpoint contract required by all user stories.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T002 [P] Create immutable Java record `PubtatorBiologicalObjectRequest(String name, List<String> biotypes, List<String> synonyms)` with Apache 2.0 header and exact field order (`name`, `biotypes`, `synonyms`) in `src/main/java/com/biopatternsg/infrastructure/adapters/dtos/PubtatorBiologicalObjectRequest.java`
- [X] T003 [P] Add `void upsertPubtatorObjects(List<PubtatorResult.KbObjectItem> objects);` (pure domain model, ≤ 3 params) to outbound port `src/main/java/com/biopatternsg/domain/ports/out/external_repositories/BiologicalObjectsRepository.java`
- [X] T004 [P] Add `void upsertPubtatorObjects(List<PubtatorResult.KbObjectItem> objects);` to application service interface `src/main/java/com/biopatternsg/application/services/BiologicalObjectsService.java`
- [X] T005 [P] Add `void upsertPubtatorObjects(List<PubtatorResult.KbObjectItem> objects);` to internal service interface `src/main/java/com/biopatternsg/infrastructure/internal_services/QueryBiologicalObjects.java`
- [X] T006 Add `@POST @Path("biological-object/pubtator") @Consumes(MediaType.APPLICATION_JSON) void upsertPubtatorObjects(List<PubtatorBiologicalObjectRequest> requests);` (returning `void` so no JAX-RS `Response` is leaked) to `src/main/java/com/biopatternsg/infrastructure/clients/internal/BiologicalObjectsHttpClient.java`

**Checkpoint**: Foundation ready — all port/service/client interfaces and outbound DTO are in place.

---

## Phase 3: User Story 1 - Dispatch Extracted Biological Objects to the Central Catalog (Priority: P1) 🎯 MVP

**Goal**: Wire `GenerateKbForPipelineUseCase` through `BiologicalObjectsService` and `BiologicalObjectsRepositoryAdapter` so extracted biological objects (both fresh and cached KB paths) are dispatched immediately after local `kb_objects` persistence, skipping empty lists.

**Independent Test**: Run `GenerateKbForPipelineUseCaseTest` and `BiologicalObjectsServiceImplTest` to verify `upsertPubtatorObjects(...)` is invoked right after `saveKbObjectItems(...)` for both uncached and cached `KnowledgeBase` paths and never invoked when PMIDs or `knowledgeBase.objects()` are empty.

### Implementation for User Story 1

- [X] T007 [P] [US1] Implement `upsertPubtatorObjects(List<PubtatorResult.KbObjectItem> objects)` with `null`/empty early-return no-op guard delegating to `biologicalObjectsRepository.upsertPubtatorObjects(objects)` in `src/main/java/com/biopatternsg/application/services/impl/BiologicalObjectsServiceImpl.java`
- [X] T008 [P] [US1] Implement `upsertPubtatorObjects(List<PubtatorResult.KbObjectItem> objects)` delegating to `queryBiologicalObjects.upsertPubtatorObjects(objects)` in `src/main/java/com/biopatternsg/infrastructure/adapters/out/BiologicalObjectsRepositoryAdapter.java`
- [X] T009 [US1] Inject `BiologicalObjectsService` (interface only) via constructor injection into `GenerateKbForPipelineUseCase`, remove the `//TODO` at line 143 of `processPmid(...)`, and invoke private helper `dispatchPubtatorBiologicalObjects(String pmid, List<PubtatorResult.KbObjectItem> objects)` immediately after `kbObjectRepository.saveKbObjectItems(pipelineId, knowledgeBase.objects())` in `src/main/java/com/biopatternsg/application/usecase/GenerateKbForPipelineUseCase.java`

### Tests for User Story 1

- [X] T010 [P] [US1] Create unit tests verifying `null`, empty, and non-empty list handling in `src/test/java/com/biopatternsg/application/services/impl/BiologicalObjectsServiceImplTest.java`
- [X] T011 [US1] Update `src/test/java/com/biopatternsg/application/usecase/GenerateKbForPipelineUseCaseTest.java` to inject mocked `BiologicalObjectsService` and assert `upsertPubtatorObjects(...)` is called after `saveKbObjectItems(...)` for both uncached and cached `KnowledgeBase` paths and skipped when PMIDs or `knowledgeBase.objects()` are empty

**Checkpoint**: User Story 1 application/use-case dispatch flow is wired and independently verified.

---

## Phase 4: User Story 2 - Normalize Biological Object Terms Before Dispatch (Priority: P1)

**Goal**: Normalize raw `PubtatorResult.KbObjectItem` entries into clean `PubtatorBiologicalObjectRequest` records via a stateless static mapper using `BiologicalTermNormalizer`, and skip HTTP invocation when no valid objects remain.

**Independent Test**: Run `BiologicalObjectsMapperTest` and `QueryBiologicalObjectsImplTest` to verify `@PREFIX_SUFFIX` normalization, plain term normalization, biotype uppercasing/deduplication, synonym fallback to `List.of(name)`, null/blank filtering, and zero HTTP calls when the mapped list is empty.

### Implementation for User Story 2

- [X] T012 [US2] Create `public final` stateless mapper `BiologicalObjectsMapper` (private constructor, zero CDI annotations, Apache 2.0 header, `.toList()`, no multi-line lambdas) with `public static` null-safe `kbObjectItemToPubtatorRequest` and `kbObjectItemListToPubtatorRequests` using `BiologicalTermNormalizer.normalize(item.name())`: skip `null` items or `null`/blank normalized names; for `@PREFIX_SUFFIX`, use clean suffix as `name`, merge uppercased `biotypePrefix` with trimmed uppercased deduplicated `item.biotypes()`, and set `synonyms` to `List.of(name)`; for plain names, use trimmed `name`, trimmed non-blank deduplicated `synonyms` (fallback to `List.of(name)` if empty), and trimmed uppercased deduplicated `biotypes` in `src/main/java/com/biopatternsg/infrastructure/mapper/BiologicalObjectsMapper.java`
- [X] T013 [US2] Implement `upsertPubtatorObjects(List<PubtatorResult.KbObjectItem> objects)` in `src/main/java/com/biopatternsg/infrastructure/internal_services/impl/QueryBiologicalObjectsImpl.java` to convert via `BiologicalObjectsMapper.kbObjectItemListToPubtatorRequests(objects)`, return early without calling `biologicalObjectsHttpClient` when mapped list is empty, and call `biologicalObjectsHttpClient.upsertPubtatorObjects(requests)` otherwise

### Tests for User Story 2

- [X] T014 [P] [US2] Create unit tests covering `null`/empty lists, `null`/blank items, `@PREFIX_SUFFIX` normalization with biotype merge and `List.of(name)` synonyms, plain names with/without synonyms, trimming, and biotype/synonym deduplication in `src/test/java/com/biopatternsg/infrastructure/mapper/BiologicalObjectsMapperTest.java`
- [X] T015 [P] [US2] Create unit tests verifying `QueryBiologicalObjectsImpl` skips `BiologicalObjectsHttpClient#upsertPubtatorObjects` for `null`/empty/all-blank mapped lists and invokes it with expected normalized requests for valid items in `src/test/java/com/biopatternsg/infrastructure/internal_services/impl/QueryBiologicalObjectsImplTest.java`

**Checkpoint**: User Stories 1 and 2 together form the complete, normalized end-to-end outbound dispatch path.

---

## Phase 5: User Story 3 - Isolate Catalog Failures from Knowledge Base Generation (Priority: P2)

**Goal**: Guarantee that any exception or timeout from `search-biological-objects` is caught and logged safely with `LogSanitizer.sanitize(...)` without failing `processPmid`, incrementing `errorCount`, or aborting `BUILD_KNOWLEDGE_BASE`.

**Independent Test**: Run `GenerateKbForPipelineUseCaseTest` with a simulated runtime exception from `BiologicalObjectsService#upsertPubtatorObjects` and verify `successCount` increments, `errorCount` remains `0`, `pubmed_results` cleanup runs, and `BUILD_KNOWLEDGE_BASE` completes with `Status.COMPLETED`.

### Implementation for User Story 3

- [X] T016 [US3] Wrap `biologicalObjectsService.upsertPubtatorObjects(objects)` inside `try / catch (Exception e)` within `dispatchPubtatorBiologicalObjects(String pmid, List<PubtatorResult.KbObjectItem> objects)` in `src/main/java/com/biopatternsg/application/usecase/GenerateKbForPipelineUseCase.java`, logging failures with `LogSanitizer.sanitize(pmid)` and `LogSanitizer.sanitize(e.getMessage())` without rethrowing

### Tests for User Story 3

- [X] T017 [US3] Add fault-isolation unit test in `src/test/java/com/biopatternsg/application/usecase/GenerateKbForPipelineUseCaseTest.java` verifying that a runtime exception thrown by `biologicalObjectsService.upsertPubtatorObjects(...)` does not fail `processPmid`, keeps `pmidsWithErrors` at `"0"`, increments `kbEventsGenerated`, deletes `pubmed_results`, and reports `BUILD_KNOWLEDGE_BASE` as `COMPLETED`

**Checkpoint**: All three user stories (US1, US2, US3) are independently verified and fault-isolated.

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: Synchronize governance documentation and execute all mandatory compilation, architecture, and regression quality gates.

- [X] T018 [P] Update `.agents/use_cases/GenerateKbForPipelineUseCase.md` (Section 2 Contracts adding `BiologicalObjectsService`, Section 3 Execution Flow, Section 4 Mermaid `sequenceDiagram`, and Section 5 fault-isolation notes)
- [X] T019 [P] Update `.agents/architecture.md` (Section 7 `search-biological-objects` endpoints to include `POST /biological-object/pubtator`)
- [X] T020 Run validation gates from `specs/008-sync-pubtator-kb-objects/quickstart.md` (`./mvnw clean compile`, `./mvnw test -Dtest=ArchitectureLayerTest,DocumentationGovernanceTest`, and `./mvnw test`) and confirm 0 failures and 0 errors

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — starts immediately.
- **Foundational (Phase 2)**: Depends on Phase 1 — blocks all user stories (`T002`–`T005` run in parallel; `T006` depends on `T002`).
- **User Story 1 (Phase 3)**: Depends on Phase 2 (`T003`, `T004`, `T005`).
- **User Story 2 (Phase 4)**: Depends on Phase 2 (`T002`, `T005`, `T006`). Can run in parallel with User Story 1 since they touch different files!
- **User Story 3 (Phase 5)**: Depends on `T009` and `T011` from User Story 1 (modifies `GenerateKbForPipelineUseCase` and `GenerateKbForPipelineUseCaseTest`).
- **Polish (Phase 6)**: `T018` and `T019` can run in parallel after Phase 5; `T020` runs last after all code and documentation edits.

### Parallel Opportunities

- **Phase 2**: `T002`, `T003`, `T004`, `T005` touch 4 distinct files and can be executed in parallel.
- **Phase 3 & Phase 4**: `T007`, `T008`, `T010`, `T012`, `T014` all touch distinct files and can run in parallel; `T013` and `T015` follow `T012`.
- **Phase 6**: `T018` and `T019` touch distinct documentation files and can run in parallel.

### Parallel Example: Phase 2 + User Story 1 & 2

```text
# Batch 1 (Phase 2 interfaces & DTO):
T002: src/main/java/com/biopatternsg/infrastructure/adapters/dtos/PubtatorBiologicalObjectRequest.java
T003: src/main/java/com/biopatternsg/domain/ports/out/external_repositories/BiologicalObjectsRepository.java
T004: src/main/java/com/biopatternsg/application/services/BiologicalObjectsService.java
T005: src/main/java/com/biopatternsg/infrastructure/internal_services/QueryBiologicalObjects.java

# Batch 2 (REST client, implementations, mapper):
T006: src/main/java/com/biopatternsg/infrastructure/clients/internal/BiologicalObjectsHttpClient.java
T007: src/main/java/com/biopatternsg/application/services/impl/BiologicalObjectsServiceImpl.java
T008: src/main/java/com/biopatternsg/infrastructure/adapters/out/BiologicalObjectsRepositoryAdapter.java
T012: src/main/java/com/biopatternsg/infrastructure/mapper/BiologicalObjectsMapper.java
```

---

## Implementation Strategy

### MVP First (User Stories 1 & 2)

1. Complete Phase 1 (Setup) and Phase 2 (Foundational).
2. Complete Phase 3 (User Story 1: end-to-end hexagonal wiring in `GenerateKbForPipelineUseCase`, `BiologicalObjectsServiceImpl`, `BiologicalObjectsRepositoryAdapter`) and Phase 4 (User Story 2: `BiologicalObjectsMapper` + `QueryBiologicalObjectsImpl`).
3. Validate with targeted unit tests (`BiologicalObjectsMapperTest`, `BiologicalObjectsServiceImplTest`, `QueryBiologicalObjectsImplTest`, `GenerateKbForPipelineUseCaseTest`).

### Full Delivery (Add User Story 3 + Governance Polish)

4. Complete Phase 5 (User Story 3: fault isolation and `LogSanitizer` logging in `GenerateKbForPipelineUseCase`).
5. Complete Phase 6 (update `.agents/use_cases/GenerateKbForPipelineUseCase.md`, `.agents/architecture.md`, and run `./mvnw clean compile`, `ArchitectureLayerTest`, `DocumentationGovernanceTest`, and full `./mvnw test`).
