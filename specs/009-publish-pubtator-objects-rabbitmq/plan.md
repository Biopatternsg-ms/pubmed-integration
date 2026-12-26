# Implementation Plan: Publish PubTator Knowledge Base Objects Directly to Message Queue

**Branch**: `009-publish-pubtator-objects-rabbitmq` | **Date**: 2026-12-24 | **Spec**: [spec.md](file:///home/yacson/Proyectos/biopatternsg-ms/services/pubmed-integration/specs/009-publish-pubtator-objects-rabbitmq/spec.md)

**Input**: Feature specification from `/specs/009-publish-pubtator-objects-rabbitmq/spec.md`

## Summary

Refactor `pubmed-integration` to publish normalized PubTator biological objects extracted during Knowledge Base generation (`GenerateKbForPipelineUseCase#resolveKnowledgeBase` on cache miss) directly to RabbitMQ (`exchange-pubtator-objects` / routing key `pubtator-objects-queue`) via a new SmallRye Reactive Messaging outgoing channel (`pubtator-objects-out`). Introduce a pure domain outbound port (`PubtatorObjectQueuePublisher`), a dedicated RabbitMQ producer adapter (`RabbitMqPubtatorObjectsPublisherAdapter`), an immutable `PubtatorObjectMessage` record DTO, per-item fault-isolated publishing with `received`/`enqueued`/`skipped`/`failed` summary logging in `BiologicalObjectsServiceImpl`, and remove the obsolete synchronous HTTP `POST /biological-object/pubtator` dispatch path while keeping all existing catalog read queries intact.

## Technical Context

**Language/Version**: Java 21
**Primary Dependencies**: Quarkus 3.31.4, SmallRye Reactive Messaging RabbitMQ (`smallrye-rabbitmq`), MicroProfile REST Client, Lombok, Jakarta CDI, `quarkus-exceptions-handler`
**Storage**: MongoDB with Panache (`pubtator_results`, `kb_events`, `kb_objects`, `pubmed_results`) — no schema changes required
**Testing**: JUnit 5, Mockito, ArchUnit (`ArchitectureLayerTest`, `DocumentationGovernanceTest`); `%test.quarkus.rabbitmq.devservices.enabled=false` for broker-free unit tests
**Target Platform**: Linux server (JVM / container microservice)
**Project Type**: Backend microservice (Hexagonal Architecture)
**Performance Goals**: Sequential per-item synchronous broker acknowledgement (`emitter.send(message).toCompletableFuture().join()`) inside parallel PMID processing (`allPmids.parallelStream()`), matching downstream consumer throughput (`max-inflight-messages=1`)
**Constraints**: Zero HTTP calls to `POST /biological-object/pubtator`; cache-hit PMIDs must never re-publish; per-item and pipeline-level fault isolation; CWE-117 log sanitization via `LogSanitizer.sanitize(...)`; deploy `pubmed-integration` before `search-biological-objects` removes its HTTP endpoint
**Scale/Scope**: Single microservice refactor (~12 main/test files modified, 2 new main classes, 1 deleted DTO, 2 documentation files updated)

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Gate Requirement | Pre-Design Status | Post-Design Status |
|---|---|---|---|
| **I. Hexagonal Layer Isolation** | `PubtatorObjectQueuePublisher` in `domain.ports.out.messaging` has zero framework imports; `application.*` depends only on `domain.*`; `RabbitMqPubtatorObjectsPublisherAdapter` in `infrastructure.adapters.out.messaging` implements the domain port | PASS | PASS |
| **II. Use Cases & Application Services Encapsulation** | `GenerateKbForPipelineUseCase` stays a thin orchestrator delegating to `BiologicalObjectsService#publishPubtatorObjects`; no direct outbound messaging port in controller or consumer | PASS | PASS |
| **III. Zero Business Logic in Adapters** | `RabbitMqPubtatorObjectsPublisherAdapter` only maps via `BiologicalObjectsMapper`, emits to `@Channel("pubtator-objects-out")`, and logs sanitized errors; `QueryBiologicalObjectsImpl` retains thin HTTP read calls only | PASS | PASS |
| **IV. Java 21 Clean Code & Method Discipline** | ≤ 3 parameters per method; constructor injection (`@RequiredArgsConstructor` / explicit constructor); immutable Java `record` for `PubtatorObjectMessage` (explicit `toString()`); `LogSanitizer.sanitize(...)` on all dynamic log inputs | PASS | PASS |
| **V. Stateless Pure Mappers, Naming & Documentation** | `BiologicalObjectsMapper` remains `public final` with private constructor and pure static methods; adapter ends with `Adapter`; `.agents/use_cases/GenerateKbForPipelineUseCase.md` and `.agents/architecture.md` updated synchronously | PASS | PASS |

**Gate Evaluation**: All constitutional gates PASS with zero violations.

## Project Structure

### Documentation (this feature)

```text
specs/009-publish-pubtator-objects-rabbitmq/
├── plan.md                                  # This file (/speckit-plan command output)
├── research.md                              # Phase 0 output (/speckit-plan command)
├── data-model.md                            # Phase 1 output (/speckit-plan command)
├── quickstart.md                            # Phase 1 output (/speckit-plan command)
├── contracts/
│   └── rabbitmq-pubtator-objects.md         # Phase 1 output (/speckit-plan command)
└── tasks.md                                 # Phase 2 output (/speckit-tasks command - NOT created by /speckit-plan)
```

### Source Code (repository root)

```text
src/main/
├── java/com/biopatternsg/
│   ├── domain/ports/out/
│   │   ├── external_repositories/
│   │   │   └── BiologicalObjectsRepository.java                  # [MODIFY] remove upsertPubtatorObjects
│   │   └── messaging/
│   │       └── PubtatorObjectQueuePublisher.java                 # [ADD] pure domain outbound port
│   ├── application/
│   │   ├── services/
│   │   │   ├── BiologicalObjectsService.java                     # [MODIFY] replace upsertPubtatorObjects with publishPubtatorObjects
│   │   │   └── impl/
│   │   │       └── BiologicalObjectsServiceImpl.java             # [MODIFY] inject PubtatorObjectQueuePublisher, per-item fault isolation & summary log
│   │   └── usecase/
│   │       └── GenerateKbForPipelineUseCase.java                 # [MODIFY] call biologicalObjectsService.publishPubtatorObjects
│   └── infrastructure/
│       ├── adapters/
│       │   ├── dtos/
│       │   │   ├── PubtatorObjectMessage.java                    # [ADD] immutable record DTO
│       │   │   └── PubtatorBiologicalObjectRequest.java          # [DELETE] obsolete HTTP DTO
│       │   └── out/
│       │       ├── BiologicalObjectsRepositoryAdapter.java       # [MODIFY] remove upsertPubtatorObjects
│       │       └── messaging/
│       │           └── RabbitMqPubtatorObjectsPublisherAdapter.java # [ADD] SmallRye RabbitMQ Emitter adapter
│       ├── clients/internal/
│       │   └── BiologicalObjectsHttpClient.java                  # [MODIFY] remove POST biological-object/pubtator
│       ├── internal_services/
│       │   ├── QueryBiologicalObjects.java                       # [MODIFY] remove upsertPubtatorObjects
│       │   └── impl/
│       │       └── QueryBiologicalObjectsImpl.java               # [MODIFY] remove upsertPubtatorObjects
│       └── mapper/
│           └── BiologicalObjectsMapper.java                      # [MODIFY] map KbObjectItem -> PubtatorObjectMessage
└── resources/
    └── application.properties                                    # [MODIFY] add pubtator-objects-out channel + %test devservices=false

src/test/java/com/biopatternsg/
├── application/
│   ├── services/impl/
│   │   └── BiologicalObjectsServiceImplTest.java                 # [MODIFY] test publishPubtatorObjects (enqueued/skipped/failed/null/empty)
│   └── usecase/
│       └── GenerateKbForPipelineUseCaseTest.java                 # [MODIFY] verify cache-miss publish, cache-hit skip, fault isolation
└── infrastructure/
    ├── adapters/out/messaging/
    │   └── RabbitMqPubtatorObjectsPublisherAdapterTest.java      # [ADD] unit tests for mapping, send().join(), null skip, error rethrow
    ├── internal_services/impl/
    │   └── QueryBiologicalObjectsImplTest.java                   # [MODIFY] remove obsolete upsert tests, keep read query tests
    └── mapper/
        └── BiologicalObjectsMapperTest.java                      # [MODIFY] update assertions to PubtatorObjectMessage

.agents/
├── architecture.md                                               # [MODIFY] update Sections 5 & 7 for pubtator-objects-out
└── use_cases/
    └── GenerateKbForPipelineUseCase.md                           # [MODIFY] update contracts, flow, sequence diagram, failure scenarios
```

**Structure Decision**: Single Quarkus Maven microservice preserving the established Hexagonal Architecture packages (`domain`, `application`, `infrastructure`). New messaging port and adapter follow the exact package paths defined by the architecture (`domain.ports.out.messaging` and `infrastructure.adapters.out.messaging`) while complying with `ArchitectureLayerTest` naming and layer rules.

## Complexity Tracking

No constitutional violations to justify.
