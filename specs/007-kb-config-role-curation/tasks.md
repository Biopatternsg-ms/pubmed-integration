---
description: "Task list for Knowledge Base Configuration & Role Curation (ADR-001)"
---

# Tasks: Knowledge Base Configuration & Role Curation

**Input**: Design documents from `/specs/007-kb-config-role-curation/`
**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md), [data-model.md](data-model.md), [kb-config-and-roles-openapi.yaml](contracts/kb-config-and-roles-openapi.yaml), [quickstart.md](quickstart.md)

**Tests**: Unit tests are explicitly requested in the source specification for all 6 new/migrated Use Cases, plus `ArchitectureLayerTest` and `DocumentationGovernanceTest` per `.specify/memory/constitution.md`.

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (`US1`, `US2`, `US3`, `US4`)
- Include exact file paths in descriptions

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Configuration properties and shared pipeline step enum values required across stories

- [X] T001 Configure `ontologies-api/mp-rest/url=${ONTOLOGIES_URL:http://ontologies:8080}` and REST client connect/read timeouts in `src/main/resources/application.properties`
- [X] T002 [P] Add `CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, and `UPDATE_BIOLOGICAL_OBJECTS` constants to `src/main/java/com/biopatternsg/domain/model/PipelineSteps.java`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Dual-role schema (`meshRoles` and `confirmedRoles`) on `KbObject` / `kb_objects` that all user stories depend on

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

- [X] T003 Update `KbObject` domain record to replace `roles` with `meshRoles` (`List<String>`) and `confirmedRoles` (`List<String>`) while keeping convenience constructors defaulting both to `Collections.emptyList()` in `src/main/java/com/biopatternsg/domain/model/KbObject.java`
- [X] T004 [P] Update `KbObjectCollection` MongoDB entity (`@MongoEntity(collection = "kb_objects")`) to replace `roles` with `meshRoles` and `confirmedRoles` (`List<String>`) in `src/main/java/com/biopatternsg/infrastructure/mongo/KbObjectCollection.java`
- [X] T005 Update `KbObjectMapper` static pure mapper to map `meshRoles` and `confirmedRoles` null-safely between `KbObjectCollection` and `KbObject` in `src/main/java/com/biopatternsg/infrastructure/mapper/KbObjectMapper.java`
- [X] T006 Update `KbObjectRepository` outbound port in `src/main/java/com/biopatternsg/domain/ports/out/repositories/KbObjectRepository.java` and `KbObjectRepositoryAdapter` in `src/main/java/com/biopatternsg/infrastructure/adapters/out/KbObjectRepositoryAdapter.java` so `BUILD_KNOWLEDGE_BASE` initializes `meshRoles` and `confirmedRoles` as `[]` and supports updating `meshRoles`/`confirmedRoles` and resetting `confirmedRoles` from `meshRoles` + normalized `biotypes`
- [X] T007 [P] Update existing `KbObject` unit tests (`KbObjectRepositoryAdapterTest.java`, `StaticMappersTest.java`, and any affected callers) in `src/test/java/com/biopatternsg/`

**Checkpoint**: Dual-role `kb_objects` foundation ready — user story implementation can now begin

---

## Phase 3: User Story 1 - Configure Knowledge Base Restriction Level (Priority: P1) 🎯 MVP

**Goal**: Persist `kb_configs` (`pipelineId`, `restrictionLevel` in `{RESTRICTED, VERY_RESTRICTED}`, `updatedBy`, `createdAt`, `updatedAt`) with idempotent upsert, retrieval by `pipelineId`, and `CONFIGURE_KNOWLEDGE_BASE = COMPLETED` notification to `config-and-control`.

**Independent Test**: Save a restriction level for a pipeline (`201 Created`), update it again (`200 OK`), retrieve it (`200 OK`), query a missing pipeline (`404 Not Found`), and verify `CONFIGURE_KNOWLEDGE_BASE = COMPLETED` with `Restriction Level` metric is reported.

- [X] T008 [P] [US1] Create `KbConfig` record (`id`, `pipelineId`, `restrictionLevel`, `updatedBy`, `createdAt`, `updatedAt`), `SaveKbConfigCommand` record (`pipelineId`, `restrictionLevel`, `userId`), and `KbConfigSaveResult` record (`config`, `created`) in `src/main/java/com/biopatternsg/domain/model/`
- [X] T009 [P] [US1] Create `SaveKbConfig` and `GetKbConfig` inbound ports in `src/main/java/com/biopatternsg/domain/ports/in/SaveKbConfig.java` and `src/main/java/com/biopatternsg/domain/ports/in/GetKbConfig.java`
- [X] T010 [P] [US1] Create `KbConfigRepository` outbound port (`upsert(KbConfig)`, `findByPipelineId(String)`) in `src/main/java/com/biopatternsg/domain/ports/out/repositories/KbConfigRepository.java`
- [X] T011 [P] [US1] Create `KbConfigCollection` (`@MongoEntity(collection = "kb_configs")`, unique `pipelineId`, `restrictionLevel`, `updatedBy`, `createdAt`, `updatedAt`) in `src/main/java/com/biopatternsg/infrastructure/mongo/KbConfigCollection.java` and static pure `KbConfigMapper` in `src/main/java/com/biopatternsg/infrastructure/mapper/KbConfigMapper.java`
- [X] T012 [US1] Implement `KbConfigRepositoryAdapter` (idempotent upsert by `pipelineId` returning `KbConfigSaveResult`, and `findByPipelineId`) in `src/main/java/com/biopatternsg/infrastructure/adapters/out/KbConfigRepositoryAdapter.java`
- [X] T013 [US1] Implement `SaveKbConfigUseCase` (validate non-blank `pipelineId`/`userId`, restrict `restrictionLevel` to `RESTRICTED` or `VERY_RESTRICTED`, upsert via `KbConfigRepository`, notify `ConfigAndControlRepository` with `CONFIGURE_KNOWLEDGE_BASE = COMPLETED` and `Restriction Level` metric, sanitize logs with `LogSanitizer`) in `src/main/java/com/biopatternsg/application/usecase/SaveKbConfigUseCase.java`
- [X] T014 [US1] Implement `GetKbConfigUseCase` (validate `pipelineId`, fetch from `KbConfigRepository`, throw `NotFoundException` if absent) in `src/main/java/com/biopatternsg/application/usecase/GetKbConfigUseCase.java`
- [X] T015 [P] [US1] Create `KbConfigRequest` (`@NotBlank pipelineId`, `@NotBlank restrictionLevel`) and `KbConfigResponse` (`id`, `pipelineId`, `restrictionLevel`, `updatedAt`) DTOs with explicit `toString()` in `src/main/java/com/biopatternsg/infrastructure/adapters/dtos/`
- [X] T016 [US1] Add `POST /pubmed/kb-config` (`201 Created` / `200 OK`, requiring `x-user-id`) and `GET /pubmed/kb-config/{pipelineId}` (`200 OK` / `404 Not Found`) endpoints to `src/main/java/com/biopatternsg/infrastructure/adapters/in/restcontrollers/PubmedController.java`
- [X] T017 [P] [US1] Write unit tests for `SaveKbConfigUseCase` and `GetKbConfigUseCase` in `src/test/java/com/biopatternsg/application/usecase/SaveKbConfigUseCaseTest.java` and `src/test/java/com/biopatternsg/application/usecase/GetKbConfigUseCaseTest.java`

**Checkpoint**: User Story 1 (MVP) is complete and independently testable

---

## Phase 4: User Story 2 - Discover Biological Object MeSH Roles Automatically (Priority: P1)

**Goal**: Migrate `FindRolesUseCase` and `ontologies` integration into `pubmed-integration` so `POST /pubmed/find-roles` evaluates local KB data (`kb_configs`, `aligned_results`, `kb_events`), resolves MeSH roles via `ontologies`, populates `meshRoles` and initializes `confirmedRoles` in `kb_objects`, and reports `FIND_ROLES` completion/failure to `config-and-control`.

**Independent Test**: Trigger `POST /pubmed/find-roles` (with and without `alignedObjects`) for a configured pipeline, verify `202 Accepted`, `meshRoles` populated from mocked/running `ontologies`, `confirmedRoles` initialized as `meshRoles` + `biotypes`, and `FIND_ROLES` metrics reported.

- [X] T018 [P] [US2] Create `RoleEvaluationSummary` record (`rolesBySymbol`, `foundMeshIds`, `entitiesWithActiveRoles`) and `FindRolesCommand` record (`pipelineId`, `alignedObjects`, `userId`) in `src/main/java/com/biopatternsg/domain/model/`
- [X] T019 [P] [US2] Create `FindRoles` inbound port in `src/main/java/com/biopatternsg/domain/ports/in/FindRoles.java` and `OntologiesRepository` outbound port (`searchMeshId(List<String>)`, `checkAllTypes(String)`) in `src/main/java/com/biopatternsg/domain/ports/out/external_repositories/OntologiesRepository.java`
- [X] T020 [P] [US2] Create `ontologies` client DTOs (`SearchMeshIdRequest`, `MeshIdResponse`, `CheckAllMeshTypesRequest`, `CheckAllMeshTypesResponse` with explicit `toString()`) in `src/main/java/com/biopatternsg/infrastructure/clients/dtos/ontologies/` and `OntologiesHttpClient` (`@RegisterRestClient(configKey = "ontologies-api")`) in `src/main/java/com/biopatternsg/infrastructure/clients/internal/OntologiesHttpClient.java`
- [X] T021 [US2] Implement `OntologiesRepositoryAdapter` (closing JAX-RS `Response` with `try-with-resources` and sanitizing logged values with `LogSanitizer`) in `src/main/java/com/biopatternsg/infrastructure/adapters/out/OntologiesRepositoryAdapter.java`
- [X] T022 [US2] Implement `FindRolesUseCase` (read `KbConfig`, fall back to `AlignedResultRepository` when `alignedObjects` is null/empty, evaluate `VERY_RESTRICTED` / `RESTRICTED` / `UNRESTRICTED` using `KbEventRepository`, query `OntologiesRepository`, persist `meshRoles` and initialize `confirmedRoles = meshRoles + biotypes` in `KbObjectRepository`, report `FIND_ROLES` `COMPLETED` with metrics or `FAILED` to `ConfigAndControlRepository`) in `src/main/java/com/biopatternsg/application/usecase/FindRolesUseCase.java`
- [X] T023 [P] [US2] Create `FindRolesRequest` (`@NotBlank pipelineId`, optional `alignedObjects`) DTO with explicit `toString()` in `src/main/java/com/biopatternsg/infrastructure/adapters/dtos/FindRolesRequest.java`
- [X] T024 [US2] Add `POST /pubmed/find-roles` (`202 Accepted` async dispatch via `@ActivateRequestContext` + `Executor`, requiring `x-user-id`) endpoint to `src/main/java/com/biopatternsg/infrastructure/adapters/in/restcontrollers/PubmedController.java`
- [X] T025 [P] [US2] Write unit tests for `FindRolesUseCase` (covering `RESTRICTED`, `VERY_RESTRICTED`, `alignedObjects` fallback, missing `KbConfig` failure, and `confirmedRoles` initialization) in `src/test/java/com/biopatternsg/application/usecase/FindRolesUseCaseTest.java`

**Checkpoint**: User Stories 1 and 2 are both functional and independently testable

---

## Phase 5: User Story 3 - Curate and Confirm Biological Object Roles (Priority: P2)

**Goal**: Expose `GET /pubmed/biological-objects/{pipelineId}` and async `PUT /pubmed/biological-objects/{pipelineId}` so users can inspect `meshRoles` and `confirmedRoles`, update `confirmedRoles` without altering `meshRoles`, and notify `config-and-control` (`UPDATE_BIOLOGICAL_OBJECTS = COMPLETED`), while keeping read-only endpoints updated for `inferences`.

**Independent Test**: Retrieve biological objects (`200 OK` with `meshRoles` and `confirmedRoles`), submit confirmed roles (`202 Accepted`), verify only `confirmedRoles` changes while `meshRoles` stays intact, and verify `UPDATE_BIOLOGICAL_OBJECTS = COMPLETED` metrics are reported.

- [X] T026 [P] [US3] Create `UpdateBiologicalObjectsCommand` record (`pipelineId`, `roles`, `userId`) in `src/main/java/com/biopatternsg/domain/model/UpdateBiologicalObjectsCommand.java`, and create `GetBiologicalObjects` and `UpdateBiologicalObjects` inbound ports in `src/main/java/com/biopatternsg/domain/ports/in/`
- [X] T027 [US3] Implement `GetBiologicalObjectsUseCase` (verify `KbConfig` and `KbObject`s exist for `pipelineId` or throw `NotFoundException`, return `BiologicalObject` list with `name`, `synonyms`, `biotypes`, `meshRoles`, `confirmedRoles`) in `src/main/java/com/biopatternsg/application/usecase/GetBiologicalObjectsUseCase.java`
- [X] T028 [US3] Implement `UpdateBiologicalObjectsUseCase` (update only `confirmedRoles` in `KbObjectRepository` preserving `meshRoles`, compute `totalBiologicalObjects`, `objectsWithRoles`, `totalRolesAssigned`, `statusMessage`, report `UPDATE_BIOLOGICAL_OBJECTS = COMPLETED` or `FAILED` to `ConfigAndControlRepository`) in `src/main/java/com/biopatternsg/application/usecase/UpdateBiologicalObjectsUseCase.java`
- [X] T029 [P] [US3] Create `BiologicalObjectResponse` and `UpdateBiologicalObjectsRequest` (`@NotNull roles`) DTOs with explicit `toString()` in `src/main/java/com/biopatternsg/infrastructure/adapters/dtos/`, and verify existing read-only `kb-objects` endpoints expose `meshRoles` and `confirmedRoles`
- [X] T030 [US3] Add `GET /pubmed/biological-objects/{pipelineId}` (`200 OK` / `404 Not Found`) and `PUT /pubmed/biological-objects/{pipelineId}` (`202 Accepted` async dispatch requiring `x-user-id`) endpoints to `src/main/java/com/biopatternsg/infrastructure/adapters/in/restcontrollers/PubmedController.java`
- [X] T031 [P] [US3] Write unit tests for `GetBiologicalObjectsUseCase` and `UpdateBiologicalObjectsUseCase` in `src/test/java/com/biopatternsg/application/usecase/GetBiologicalObjectsUseCaseTest.java` and `src/test/java/com/biopatternsg/application/usecase/UpdateBiologicalObjectsUseCaseTest.java`

**Checkpoint**: User Stories 1, 2, and 3 are all functional and independently testable

---

## Phase 6: User Story 4 - Reset Confirmed Roles to Default Mappings (Priority: P3)

**Goal**: Allow researchers to reset `confirmedRoles` for a pipeline back to `meshRoles` + `biotypes` without querying `ontologies` and without altering `meshRoles`.

**Independent Test**: Call `POST /pubmed/biological-objects/{pipelineId}/reset` after manual edits, verify `200 OK`, `confirmedRoles` restored from `meshRoles` + `biotypes`, `meshRoles` unchanged, and zero calls to `ontologies`.

- [X] T032 [P] [US4] Create `ResetBiologicalObjectsRoles` inbound port in `src/main/java/com/biopatternsg/domain/ports/in/ResetBiologicalObjectsRoles.java`
- [X] T033 [US4] Implement `ResetBiologicalObjectsRolesUseCase` (verify `KbConfig` and `KbObject`s exist for `pipelineId` or throw `NotFoundException`, restore `confirmedRoles` from stored `meshRoles` + normalized `biotypes` via `KbObjectRepository` without calling `OntologiesRepository` and without modifying `meshRoles`) in `src/main/java/com/biopatternsg/application/usecase/ResetBiologicalObjectsRolesUseCase.java`
- [X] T034 [US4] Add `POST /pubmed/biological-objects/{pipelineId}/reset` (`200 OK` / `404 Not Found`, requiring `x-user-id`) endpoint to `src/main/java/com/biopatternsg/infrastructure/adapters/in/restcontrollers/PubmedController.java`
- [X] T035 [P] [US4] Write unit tests for `ResetBiologicalObjectsRolesUseCase` in `src/test/java/com/biopatternsg/application/usecase/ResetBiologicalObjectsRolesUseCaseTest.java`

**Checkpoint**: All 4 user stories are independently functional

---

## Phase 7: Polish, Governance & Cross-Cutting Concerns

**Purpose**: Legacy cleanup, mandatory Use Case documentation governance, and full verification gates

- [X] T036 [P] Reconcile legacy `UpdateKbObjectRolesUseCase` and `ResetKbObjectRolesUseCase` (update to `confirmedRoles` or remove if superseded, ensuring no orphan docs remain in `.agents/use_cases/`)
- [X] T037 [P] Add Use Case documentation with Mermaid `sequenceDiagram` in `.agents/use_cases/` for `SaveKbConfigUseCase.md`, `GetKbConfigUseCase.md`, `FindRolesUseCase.md`, `GetBiologicalObjectsUseCase.md`, `UpdateBiologicalObjectsUseCase.md`, and `ResetBiologicalObjectsRolesUseCase.md`, and index all of them in `.agents/use_cases/README.md` and Section 5 of `.agents/architecture.md`
- [X] T038 Run `./mvnw clean compile`, `./mvnw test -Dtest=ArchitectureLayerTest,DocumentationGovernanceTest`, and `./mvnw test` to verify compilation, ArchUnit rules, documentation governance, and all unit tests pass

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — can start immediately
- **Foundational (Phase 2)**: Depends on Setup — BLOCKS all user stories
- **User Story 1 (Phase 3)**: Depends on Phase 2 — MVP
- **User Story 2 (Phase 4)**: Depends on Phase 2 and US1 `KbConfigRepository` (`T010`–`T012`)
- **User Story 3 (Phase 5)**: Depends on Phase 2 and US1 `KbConfigRepository` (`T010`–`T012`)
- **User Story 4 (Phase 6)**: Depends on Phase 2 and US1 `KbConfigRepository` (`T010`–`T012`)
- **Polish & Governance (Phase 7)**: Depends on all desired user stories being complete

### Parallel Opportunities

- Within Phase 1: `T001` and `T002` can run in parallel.
- Within Phase 2: `T004` can run in parallel with `T003`; `T007` runs after `T003`–`T006`.
- Within US1: `T008`, `T009`, `T010`, `T011`, `T015` can run in parallel before `T012`–`T014` and `T016`.
- Within US2: `T018`, `T019`, `T020`, `T023` can run in parallel before `T021`, `T022`, `T024`.
- Within US3: `T026`, `T029` can run in parallel before `T027`, `T028`, `T030`.
- Within Phase 7: `T036` and `T037` can run in parallel before `T038`.

---

## Parallel Example: User Story 1

```text
T008 [P] [US1] Domain records (KbConfig, SaveKbConfigCommand, KbConfigSaveResult)
T009 [P] [US1] Inbound ports (SaveKbConfig, GetKbConfig)
T010 [P] [US1] Outbound port (KbConfigRepository)
T011 [P] [US1] Persistence entity & mapper (KbConfigCollection, KbConfigMapper)
T015 [P] [US1] REST DTOs (KbConfigRequest, KbConfigResponse)
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1 (Setup) + Phase 2 (Foundational dual-role `kb_objects` schema)
2. Complete Phase 3 (User Story 1: `kb_configs` upsert/get + `CONFIGURE_KNOWLEDGE_BASE` notification)
3. **STOP and VALIDATE**: Run unit tests for `SaveKbConfigUseCase` and `GetKbConfigUseCase`

### Incremental Delivery

1. Setup + Foundational → Dual-role `kb_objects` ready
2. Add User Story 1 → KB Configuration MVP ready
3. Add User Story 2 → Automated `FIND_ROLES` via `ontologies`
4. Add User Story 3 → Biological Objects curation (`GET` / `PUT`)
5. Add User Story 4 → Deterministic `Reset Roles`
6. Polish & Governance → `.agents/use_cases/*.md`, ArchUnit, and full test suite pass
