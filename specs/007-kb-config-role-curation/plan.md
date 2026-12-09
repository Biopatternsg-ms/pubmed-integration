# Implementation Plan: Knowledge Base Configuration & Role Curation

**Branch**: `007-kb-config-role-curation` | **Date**: 2026-12-08 | **Spec**: [spec.md](spec.md)
**Input**: Feature specification from `/specs/007-kb-config-role-curation/spec.md`

## Summary

Make `pubmed-integration` the single source of truth for Knowledge Base configuration (`kb_configs`), MeSH role discovery (`FIND_ROLES` via `ontologies`), and biological object role curation (`meshRoles` vs `confirmedRoles` in `kb_objects`), while reporting `CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, and `UPDATE_BIOLOGICAL_OBJECTS` step progress to `config-and-control` and exposing `meshRoles` + `confirmedRoles` read-only for `inferences`.

## Technical Context

**Language/Version**: Java 21 (`maven.compiler.release=21`)
**Primary Dependencies**: Quarkus 3.31.4 (`quarkus-mongodb-panache`, `quarkus-rest-client-jackson`, `quarkus-hibernate-validator`, `quarkus-exceptions-handler`), Lombok
**Storage**: MongoDB (`kb_configs` new collection, `kb_objects` updated schema with `meshRoles` and `confirmedRoles`, existing `kb_events` and `alignedResults`)
**Testing**: JUnit 5, Mockito, ArchUnit (`ArchitectureLayerTest`, `DocumentationGovernanceTest`)
**Target Platform**: Linux container / JVM microservice
**Project Type**: Single Quarkus microservice (Hexagonal Architecture)
**Performance Goals**: Synchronous `POST /pubmed/kb-config`, `GET /pubmed/kb-config/{pipelineId}`, `GET /pubmed/biological-objects/{pipelineId}`, and `POST /pubmed/biological-objects/{pipelineId}/reset`; asynchronous `202 Accepted` dispatch via managed `Executor` for `POST /pubmed/find-roles` and `PUT /pubmed/biological-objects/{pipelineId}`
**Constraints**: Strict Hexagonal Architecture (`domain.*` pure, `application.*` depends only on `domain.*`, `infrastructure.*` calls `domain.ports.in.*` only), max 3 parameters per method, static pure mappers, CWE-117 `LogSanitizer.sanitize(...)` on all external log values, Apache 2.0 headers, `.agents/use_cases/<UseCase>.md` + `README.md` + `architecture.md` governance
**Scale/Scope**: 6 use cases (`SaveKbConfigUseCase`, `GetKbConfigUseCase`, `FindRolesUseCase`, `GetBiologicalObjectsUseCase`, `UpdateBiologicalObjectsUseCase`, `ResetBiologicalObjectsRolesUseCase`), 1 new MongoDB collection (`kb_configs`), 1 new external REST client (`ontologies-api`), 6 new/migrated REST endpoints on `PubmedController`

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

- **I. Hexagonal Layer Isolation**: PASS — Domain models (`KbConfig`, updated `KbObject`, `RoleEvaluationSummary`, `PipelineSteps`) and ports (`domain.ports.in.*`, `domain.ports.out.*`) remain pure Java with zero framework imports; application use cases depend only on `domain.*`; `PubmedController` depends strictly on `domain.ports.in.*`.
- **II. Use Cases & Application Services Encapsulation**: PASS — Each operation enters through a dedicated Inbound Port implemented by a single-responsibility `*UseCase` (`SaveKbConfigUseCase`, `GetKbConfigUseCase`, `FindRolesUseCase`, `GetBiologicalObjectsUseCase`, `UpdateBiologicalObjectsUseCase`, `ResetBiologicalObjectsRolesUseCase`).
- **III. Zero Business Logic in Inbound & Outbound Adapters**: PASS — `PubmedController` validates `@Valid` DTOs, extracts `userId` from `SessionUtils`, dispatches async tasks via `@ActivateRequestContext` + `Executor` + `CompletableFuture.runAsync(...)`, and returns `Response`; `KbConfigRepositoryAdapter`, `KbObjectRepositoryAdapter`, and `OntologiesRepositoryAdapter` convert MongoDB/HTTP DTOs to Domain Models.
- **IV. Java 21 Clean Code & Method Discipline**: PASS — All methods keep ≤3 parameters (encapsulating inputs into records/commands where needed), JAX-RS `Response` closed with `try-with-resources`, explicit `toString()` on all models/DTOs, and `LogSanitizer.sanitize(...)` applied to all external/user values logged.
- **V. Stateless Pure Mappers, Naming Conventions & Use Case Documentation**: PASS — `KbConfigMapper` and updated `KbObjectMapper` are `public final` static utility classes; all `*UseCase`, `*Controller`, `*Adapter` names follow ArchUnit rules; `.agents/use_cases/*.md`, `.agents/use_cases/README.md`, and `.agents/architecture.md` Section 5 will be updated in lockstep.

## Project Structure

### Documentation (this feature)

```text
specs/007-kb-config-role-curation/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── kb-config-and-roles-openapi.yaml
└── tasks.md             # Created by /speckit-tasks
```

### Source Code (repository root)

```text
src/main/java/com/biopatternsg/
├── domain/
│   ├── model/           # KbConfig, KbObject (meshRoles + confirmedRoles), RoleEvaluationSummary, PipelineSteps, SaveKbConfigCommand, FindRolesCommand, UpdateBiologicalObjectsCommand
│   └── ports/
│       ├── in/          # SaveKbConfig, GetKbConfig, FindRoles, GetBiologicalObjects, UpdateBiologicalObjects, ResetBiologicalObjectsRoles
│       └── out/
│           ├── repositories/            # KbConfigRepository, updated KbObjectRepository
│           └── external_repositories/   # OntologiesRepository
├── application/
│   └── usecase/         # SaveKbConfigUseCase, GetKbConfigUseCase, FindRolesUseCase, GetBiologicalObjectsUseCase, UpdateBiologicalObjectsUseCase, ResetBiologicalObjectsRolesUseCase
└── infrastructure/
    ├── adapters/
    │   ├── dtos/        # KbConfigRequest, KbConfigResponse, FindRolesRequest, UpdateBiologicalObjectsRequest, BiologicalObjectResponse
    │   ├── in/restcontrollers/PubmedController.java
    │   └── out/         # KbConfigRepositoryAdapter, KbObjectRepositoryAdapter, OntologiesRepositoryAdapter
    ├── clients/
    │   ├── dtos/ontologies/ # SearchMeshIdRequest, MeshIdResponse, CheckAllMeshTypesRequest, CheckAllMeshTypesResponse
    │   └── internal/    # OntologiesHttpClient
    ├── mapper/          # KbConfigMapper, KbObjectMapper
    └── mongo/           # KbConfigCollection, KbObjectCollection
```

**Structure Decision**: Single Quarkus project following the existing `domain` / `application` / `infrastructure` hexagonal package layout, with unit tests mirroring `src/test/java/com/biopatternsg/...` and Use Case documentation under `.agents/use_cases/`.

## Complexity Tracking

No Constitution Check violations.
