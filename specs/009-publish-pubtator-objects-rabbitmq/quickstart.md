# Quickstart Validation Guide: Publish PubTator KB Objects to RabbitMQ

**Feature**: `009-publish-pubtator-objects-rabbitmq`
**Spec**: [spec.md](file:///home/yacson/Proyectos/biopatternsg-ms/services/pubmed-integration/specs/009-publish-pubtator-objects-rabbitmq/spec.md)
**Contract**: [rabbitmq-pubtator-objects.md](file:///home/yacson/Proyectos/biopatternsg-ms/services/pubmed-integration/specs/009-publish-pubtator-objects-rabbitmq/contracts/rabbitmq-pubtator-objects.md)

## Prerequisites

- Java 21 (`java -version`)
- Maven Wrapper (`./mvnw`) in `services/pubmed-integration`
- No live RabbitMQ broker required for automated unit tests (`%test.quarkus.rabbitmq.devservices.enabled=false`)

## 1. Compile & Verify Architecture / Documentation Governance

```bash
./mvnw clean compile
./mvnw test -Dtest=ArchitectureLayerTest,DocumentationGovernanceTest
```

**Expected outcome**:
- Clean compilation with zero errors.
- All ArchUnit layer isolation, naming (`*Adapter`, `*UseCase`), constructor injection, and static mapper rules pass.
- Documentation governance verifies `.agents/use_cases/GenerateKbForPipelineUseCase.md` and `.agents/architecture.md` are indexed and consistent.

## 2. Run Targeted Feature Unit Tests

```bash
./mvnw test -Dtest=BiologicalObjectsMapperTest,RabbitMqPubtatorObjectsPublisherAdapterTest,BiologicalObjectsServiceImplTest,GenerateKbForPipelineUseCaseTest,QueryBiologicalObjectsImplTest
```

**Expected outcomes**:
- `BiologicalObjectsMapperTest`: Verifies `@PREFIX_SUFFIX` normalization, plain-name normalization, biotype uppercasing/deduplication, synonym fallback to `[name]`, and `null`/blank filtering returning `PubtatorObjectMessage` (see [data-model.md](file:///home/yacson/Proyectos/biopatternsg-ms/services/pubmed-integration/specs/009-publish-pubtator-objects-rabbitmq/data-model.md)).
- `RabbitMqPubtatorObjectsPublisherAdapterTest`: Verifies mapping to `PubtatorObjectMessage`, synchronous `emitter.send(message).toCompletableFuture().join()`, early return for invalid/null items, and sanitized error logging + rethrow on broker failure.
- `BiologicalObjectsServiceImplTest`: Verifies null/empty guard returning `0`, accurate `received`/`enqueued`/`skipped`/`failed` counts, and per-item fault isolation (one item failing does not stop remaining items).
- `GenerateKbForPipelineUseCaseTest`: Verifies cache-miss PMIDs call `publishPubtatorObjects(...)`, cache-hit PMIDs do NOT publish to RabbitMQ, and broker outages do not fail the PMID or `BUILD_KNOWLEDGE_BASE` step.
- `QueryBiologicalObjectsImplTest`: Verifies existing catalog read queries continue working without regression.

## 3. Verify Complete Removal of Obsolete HTTP Dispatch Path

```bash
grep -rn "biological-object/pubtator\|upsertPubtatorObjects\|PubtatorBiologicalObjectRequest" src/
```

**Expected outcome**: Zero matches in `src/main` and `src/test`.

## 4. Run Full Test Suite

```bash
./mvnw test
```

**Expected outcome**: 0 failures, 0 errors across the entire service test suite.
