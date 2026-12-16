# Research: Knowledge Base Configuration & Role Curation

**Feature**: `007-kb-config-role-curation` | **Date**: 2026-12-08

## 1. Dual-Role Model (`meshRoles` vs `confirmedRoles`) in `kb_objects`

- **Decision**: Replace the single `roles` field on `KbObjectCollection` (`kb_objects`) and `KbObject` domain record with two explicit fields: `meshRoles` and `confirmedRoles`.
- **Rationale**: `01-spec-pubmed-integration.md` (ADR-001) requires preserving raw MeSH ontology discovery results (`meshRoles`) separately from user-curated/default-initialized roles (`confirmedRoles`). Because no historical production data exists, a clean schema replacement without migration scripts is appropriate.
- **Alternatives considered**: Keeping `roles` as an alias for `confirmedRoles` and adding only `meshRoles`. Rejected because explicit `meshRoles` + `confirmedRoles` naming eliminates ambiguity for downstream read-only consumers (`inferences`) and matches the ADR-001 contract directly.

## 2. `KbConfig` Persistence (`kb_configs`) & Upsert Semantics

- **Decision**: Introduce `KbConfig` domain record (`id`, `pipelineId`, `restrictionLevel`, `updatedBy`, `createdAt`, `updatedAt`), `KbConfigCollection` (`@MongoEntity(collection = "kb_configs")`), `KbConfigRepository` outbound port, `KbConfigRepositoryAdapter`, and `KbConfigMapper` static pure mapper. Enforce uniqueness on `pipelineId` via upsert (`UpdateOptions().upsert(true)`) and a MongoDB unique index on `pipelineId` (or atomic find-and-update returning created vs updated state).
- **Rationale**: `POST /pubmed/kb-config` must return `201 Created` on initial creation and `200 OK` on subsequent updates for the same `pipelineId`, while remaining idempotent and concurrency-safe.
- **Alternatives considered**: Separate `POST` (create) and `PUT` (update) endpoints. Rejected because the ADR-001 contract specifies a single `POST /pubmed/kb-config` upsert endpoint.

## 3. `FindRolesUseCase` Migration & Local Data Access

- **Decision**: Migrate `FindRolesUseCase` from `inferences` into `pubmed-integration`, adapting it to read `KbConfig` locally from `KbConfigRepository`, aligned objects from `AlignedResultRepository` (when `alignedObjects` in the request is null/empty), `KbEvent`s from `KbEventRepository`, and `KbObject`s from `KbObjectRepository`. Persist `meshRoles` (from `ontologies`) and initialize `confirmedRoles` (union of `meshRoles` + normalized uppercase `biotypes`) directly on `kb_objects`.
- **Rationale**: Eliminates runtime dependency on `inferences` during Knowledge Base construction and keeps `pubmed-integration` as the single source of truth for KB data.
- **Alternatives considered**: Calling `inferences` over HTTP to compute roles. Rejected as it violates ADR-001.

## 4. `Ontologies` Outbound Integration

- **Decision**: Add `OntologiesRepository` outbound port (`domain.ports.out.external_repositories`), `OntologiesHttpClient` (`@RegisterRestClient(configKey = "ontologies-api")`), client DTOs (`SearchMeshIdRequest`, `MeshIdResponse`, `CheckAllMeshTypesRequest`, `CheckAllMeshTypesResponse`), and `OntologiesRepositoryAdapter` (`infrastructure.adapters.out`) with `try-with-resources` closing JAX-RS `Response` and `LogSanitizer.sanitize(...)` on all logged external values. Configure `ontologies-api/mp-rest/url=${ONTOLOGIES_URL:http://ontologies:8080}` and timeouts in `application.properties`.
- **Rationale**: Follows `constitution.md` Principles I, III, IV (CWE-117 log sanitization, JAX-RS `Response` resource safety, ≤3 method parameters) and matches existing internal client patterns (`ConfigAndControlHttpClient`, `BiologicalObjectsHttpClient`).
- **Alternatives considered**: Reusing `inferences` client DTOs directly in `domain`. Rejected by Hexagonal Layer Isolation (Principle I).

## 5. Biological Objects Curation & Legacy `KbObjectRoles` Use Cases

- **Decision**: Implement `GetBiologicalObjectsUseCase`, `UpdateBiologicalObjectsUseCase`, and `ResetBiologicalObjectsRolesUseCase` behind dedicated inbound ports (`GetBiologicalObjects`, `UpdateBiologicalObjects`, `ResetBiologicalObjectsRoles`) exposed on `PubmedController` under `/pubmed/biological-objects/{pipelineId}` and `/pubmed/biological-objects/{pipelineId}/reset`. Update `KbObjectMapper` and existing `kb-objects` read-only endpoints so `meshRoles` and `confirmedRoles` are exposed to `inferences`. Review existing `UpdateKbObjectRolesUseCase` / `ResetKbObjectRolesUseCase` during task breakdown to update them to `confirmedRoles` or remove them if unused (keeping `.agents/use_cases/` synchronized for `DocumentationGovernanceTest`).
- **Rationale**: Ensures `DocumentationGovernanceTest` and `ArchitectureLayerTest` pass without orphan docs or duplicate role-mutation paths.
- **Alternatives considered**: Keeping two parallel sets of role-update use cases. Rejected to avoid duplicated logic.

## 6. Async Execution & `PipelineSteps` Notifications

- **Decision**: Add `CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, and `UPDATE_BIOLOGICAL_OBJECTS` to `PipelineSteps` enum. Execute `POST /pubmed/find-roles` and `PUT /pubmed/biological-objects/{pipelineId}` asynchronously using the existing `@ActivateRequestContext` + managed `Executor` + `CompletableFuture.runAsync(...)` pattern in `PubmedController`, capturing `userId` from `SessionUtils` before async dispatch. Report `COMPLETED` / `FAILED` step updates via `ConfigAndControlRepository`.
- **Rationale**: Matches `constitution.md` Principle III and existing `202 Accepted` endpoints in `PubmedController`.
- **Alternatives considered**: Using `@Asynchronous` or Vert.x event bus directly in controllers. Rejected for inconsistency with existing `PubmedController` patterns.
