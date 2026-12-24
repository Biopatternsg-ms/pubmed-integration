# Implementation Plan: Sync PubTator Knowledge Base Objects to Biological Objects Catalog

**Branch**: `008-sync-pubtator-kb-objects` | **Date**: 2026-12-23 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/008-sync-pubtator-kb-objects/spec.md`

## Summary

Integrate `pubmed-integration`'s Knowledge Base generation flow (`GenerateKbForPipelineUseCase#processPmid`) with `search-biological-objects`'s asynchronous batch upsert endpoint (`POST /biological-object/pubtator`). Immediately after persisting extracted biological objects locally via `kbObjectRepository.saveKbObjectItems(...)`, `GenerateKbForPipelineUseCase` will dispatch `knowledgeBase.objects()` through `BiologicalObjectsService` -> `BiologicalObjectsRepository` -> `BiologicalObjectsRepositoryAdapter` -> `QueryBiologicalObjects` -> `BiologicalObjectsHttpClient`. A new stateless `BiologicalObjectsMapper` will normalize terms via `BiologicalTermNormalizer` into immutable `PubtatorBiologicalObjectRequest` records, skip HTTP calls when no valid objects remain, and isolate any catalog failures inside `GenerateKbForPipelineUseCase` with `LogSanitizer`-protected error logging so `BUILD_KNOWLEDGE_BASE` never fails due to catalog unavailability.

## Technical Context

**Language/Version**: Java 21  
**Primary Dependencies**: Quarkus 3.31.4, MicroProfile REST Client, Lombok, Jakarta Bean Validation, ArchUnit, JUnit 5, Mockito  
**Storage**: MongoDB with Panache (no schema or collection changes; existing `kb_objects` and `pubtator_results` unchanged)  
**Testing**: JUnit 5 + Mockito unit tests, ArchUnit (`ArchitectureLayerTest`), documentation governance (`DocumentationGovernanceTest`) via `./mvnw test`  
**Target Platform**: Linux server (JVM container microservice)  
**Project Type**: Backend web microservice (Hexagonal Architecture)  
**Performance Goals**: Non-blocking per-PMID dispatch leveraging `search-biological-objects` `202 Accepted` async processing within existing `allPmids.parallelStream()` execution  
**Constraints**: Strict Hexagonal Architecture boundaries, ≤ 3 parameters per new/modified method, stateless pure mappers without CDI annotations, CWE-117 log sanitization (`LogSanitizer.sanitize`), zero unclosed JAX-RS `Response` objects, Apache 2.0 license headers  
**Scale/Scope**: Single-service outbound integration touching 7 existing production files, 2 new production files (`PubtatorBiologicalObjectRequest`, `BiologicalObjectsMapper`), 4 unit test files, and 2 governance docs (`.agents/use_cases/GenerateKbForPipelineUseCase.md`, `.agents/architecture.md`)

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Pre-Design Gate | Post-Design Gate | Verification Notes |
| --- | --- | --- | --- |
| **I. Hexagonal Layer Isolation** | PASS | PASS | `BiologicalObjectsRepository` (Domain) accepts pure `PubtatorResult.KbObjectItem`; `BiologicalObjectsService` / `GenerateKbForPipelineUseCase` (Application) depend only on `domain..` and `application.services..`; `PubtatorBiologicalObjectRequest`, `BiologicalObjectsMapper`, `QueryBiologicalObjectsImpl`, and `BiologicalObjectsHttpClient` stay strictly in `infrastructure..`. |
| **II. Use Cases & Application Services Encapsulation** | PASS | PASS | `GenerateKbForPipelineUseCase` injects `BiologicalObjectsService` (interface only) and delegates dispatch through a dedicated private helper `dispatchPubtatorBiologicalObjects`. `BiologicalObjectsServiceImpl` guards null/empty lists and delegates to `BiologicalObjectsRepository`. |
| **III. Zero Business Logic in Inbound & Outbound Adapters** | PASS | PASS | No inbound controller/consumer changes. `BiologicalObjectsRepositoryAdapter` delegates directly to `QueryBiologicalObjects`. `QueryBiologicalObjectsImpl` maps via `BiologicalObjectsMapper` and skips empty HTTP payloads. |
| **IV. Java 21 Clean Code & Method Discipline** | PASS | PASS | All new/modified methods take ≤ 3 parameters. `PubtatorBiologicalObjectRequest` is a Java `record` (explicit `toString()`). `BiologicalObjectsHttpClient#upsertPubtatorObjects` returns `void` (no JAX-RS `Response` leak). `LogSanitizer.sanitize(...)` wraps `pmid` and `e.getMessage()`. Uses `.toList()`, no multi-line lambdas, Apache 2.0 headers. |
| **V. Stateless Pure Mappers, Naming Conventions & Use Case Documentation** | PASS | PASS | `BiologicalObjectsMapper` is `public final`, private constructor, zero CDI annotations, `public static` null-safe methods. Naming conventions (`*UseCase`, `*Adapter`) preserved. `.agents/use_cases/GenerateKbForPipelineUseCase.md` and `.agents/architecture.md` updated synchronously. |

## Project Structure

### Documentation (this feature)

```text
specs/008-sync-pubtator-kb-objects/
├── plan.md                                      # This file (/speckit-plan output)
├── research.md                                  # Phase 0 research decisions
├── data-model.md                                # Phase 1 entities & normalization rules
├── quickstart.md                                # Phase 1 validation guide
├── contracts/
│   └── biological-objects-pubtator-upsert.md    # Phase 1 outbound HTTP & port contracts
└── tasks.md                                     # Phase 2 output (/speckit-tasks - NOT created here)
```

### Source Code (repository root)

```text
src/main/java/com/biopatternsg/
├── domain/
│   └── ports/out/external_repositories/
│       └── BiologicalObjectsRepository.java             # MODIFY: add upsertPubtatorObjects
├── application/
│   ├── services/
│   │   ├── BiologicalObjectsService.java                # MODIFY: add upsertPubtatorObjects
│   │   └── impl/
│   │       └── BiologicalObjectsServiceImpl.java        # MODIFY: guard empty & delegate
│   └── usecase/
│       └── GenerateKbForPipelineUseCase.java            # MODIFY: inject service, replace TODO, fault-isolated dispatch
└── infrastructure/
    ├── adapters/
    │   ├── dtos/
    │   │   └── PubtatorBiologicalObjectRequest.java     # NEW: immutable record (name, biotypes, synonyms)
    │   └── out/
    │       └── BiologicalObjectsRepositoryAdapter.java  # MODIFY: delegate upsertPubtatorObjects
    ├── clients/internal/
    │   └── BiologicalObjectsHttpClient.java             # MODIFY: add POST biological-object/pubtator
    ├── internal_services/
    │   ├── QueryBiologicalObjects.java                  # MODIFY: add upsertPubtatorObjects
    │   └── impl/
    │       └── QueryBiologicalObjectsImpl.java          # MODIFY: map, guard empty, call HTTP client
    └── mapper/
        └── BiologicalObjectsMapper.java                 # NEW: stateless static mapper using BiologicalTermNormalizer

src/test/java/com/biopatternsg/
├── application/
│   ├── services/impl/
│   │   └── BiologicalObjectsServiceImplTest.java        # NEW: guard empty & delegation tests
│   └── usecase/
│       └── GenerateKbForPipelineUseCaseTest.java        # MODIFY: verify dispatch, skip empty, fault isolation
└── infrastructure/
    ├── internal_services/impl/
    │   └── QueryBiologicalObjectsImplTest.java          # NEW: empty skip & HTTP dispatch tests
    └── mapper/
        └── BiologicalObjectsMapperTest.java             # NEW: normalization, deduplication, edge cases

.agents/
├── architecture.md                                      # MODIFY: Section 7 search-biological-objects endpoints
└── use_cases/
    └── GenerateKbForPipelineUseCase.md                  # MODIFY: Contracts, Flow, Sequence Diagram, Fault Isolation
```

**Structure Decision**: Single Quarkus Maven microservice following the existing 3-layer Hexagonal Architecture (`domain`, `application`, `infrastructure`) with synchronized `.agents/` governance documentation and mirrored JUnit 5 test packages.

## Complexity Tracking

No Constitution Check violations. All changes fit cleanly within existing hexagonal layers and governance constraints.
