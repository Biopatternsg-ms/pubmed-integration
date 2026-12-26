# Quickstart Validation Guide: Sync PubTator KB Objects

**Feature**: `008-sync-pubtator-kb-objects`  
**Date**: 2026-12-23

## Prerequisites

- Java 21 (`java -version`)
- Maven Wrapper (`./mvnw`) inside `services/pubmed-integration`
- Reference contracts:
  - [Data Model](data-model.md)
  - [Outbound Endpoint Contract](contracts/biological-objects-pubtator-upsert.md)

## 1. Compile & Refresh Bytecode

```bash
./mvnw clean compile
```

**Expected outcome**: Clean compilation with zero errors and updated `target/classes` for ArchUnit scanning.

## 2. Verify Hexagonal Architecture & Documentation Governance

```bash
./mvnw test -Dtest=ArchitectureLayerTest,DocumentationGovernanceTest
```

**Expected outcome**:
- All ArchUnit hexagonal isolation and naming convention tests pass (`domain` isolated, `application` isolated from `infrastructure`, naming conventions intact).
- All documentation governance checks pass (`.agents/use_cases/GenerateKbForPipelineUseCase.md` and `.agents/architecture.md` synchronized).

## 3. Run Targeted Feature Unit Tests

```bash
./mvnw test -Dtest=GenerateKbForPipelineUseCaseTest,BiologicalObjectsMapperTest,BiologicalObjectsServiceImplTest,QueryBiologicalObjectsImplTest
```

**Expected validation scenarios**:
1. **Fresh & Cached KB Dispatch**: `GenerateKbForPipelineUseCase` invokes `BiologicalObjectsService#upsertPubtatorObjects` immediately after `KbObjectRepository#saveKbObjectItems` for both uncached and cached `KnowledgeBase` paths.
2. **Empty Guard**: No dispatch occurs when PMIDs are empty, `knowledgeBase.objects()` is empty, or `BiologicalObjectsMapper` filters out all items.
3. **Normalization Rules**: `BiologicalObjectsMapper` correctly handles `null`/empty inputs, `@PREFIX_SUFFIX` names, plain names, blank names, biotype uppercasing/deduplication, and synonym fallback to `[name]`.
4. **Fault Isolation**: When `BiologicalObjectsService#upsertPubtatorObjects` throws a runtime exception, `GenerateKbForPipelineUseCase` catches and logs it safely, still increments `successCount`, cleans up `pubmed_results`, and marks `BUILD_KNOWLEDGE_BASE` as `COMPLETED`.

## 4. Run Full Regression Suite

```bash
./mvnw test
```

**Expected outcome**: All unit, mapper, adapter, and architecture tests pass with 0 failures and 0 errors.
