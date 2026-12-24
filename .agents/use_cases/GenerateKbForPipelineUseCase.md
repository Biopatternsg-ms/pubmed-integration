# GenerateKbForPipelineUseCase

## 1. Business Problem and Purpose
To construct the biological Knowledge Base (KB) for a pipeline, annotated PubTator3 documents for all pipeline PMIDs must be transformed into normalized biological events (`kb_events`) and biological objects with synonyms and biotypes (`kb_objects`). This use case orchestrates parallel processing across all pipeline PMIDs, reuses previously computed KB fragments cached on `pubtator_results` whenever available (calling `build-knowledge-base` only on cache misses), publishes freshly extracted normalized biological objects directly to RabbitMQ (`exchange-pubtator-objects` / `pubtator-objects-queue`) for asynchronous catalog ingestion, upserts deduplicated events and objects into MongoDB, cleans up temporary `pubmed_results`, and reports `BUILD_KNOWLEDGE_BASE` status and metrics to `config-and-control`.

## 2. Contracts
- **Inbound Port:** `com.biopatternsg.domain.ports.in.GenerateKbForPipeline`
  - `void execute(String pipelineId, String userId)`
- **Outbound Ports:**
  - `com.biopatternsg.domain.ports.out.repositories.PubtatorPmidReaderRepository`
    - `List<String> findPubmedIdsByPipelineId(String pipelineId)`
  - `com.biopatternsg.domain.ports.out.repositories.PubtatorResultRepository`
    - `PubtatorResult findByPmid(String pmid)`
    - `void updateKnowledgeBase(String pmid, PubtatorResult.KnowledgeBase knowledgeBase)`
  - `com.biopatternsg.domain.ports.out.external_repositories.BuildKnowledgeBaseRepoWeb`
    - `GenerateKbResult generateKnowledgeBase(String pipelineId, PubtatorResult pubtatorResult)`
  - `com.biopatternsg.domain.ports.out.repositories.KbEventRepository`
    - `void upsert(KbEvent event)`
  - `com.biopatternsg.domain.ports.out.repositories.KbObjectRepository`
    - `void saveKbObjectItems(String pipelineId, List<PubtatorResult.KbObjectItem> objects)`
  - `com.biopatternsg.domain.ports.out.repositories.PubmedResultRepository`
    - `void deleteByPipelineId(String pipelineId)`
  - `com.biopatternsg.domain.ports.out.external_repositories.ConfigAndControlRepository`
    - `void updateStep(PipelineStepUpdate update)`
  - `com.biopatternsg.domain.ports.out.messaging.PubtatorObjectQueuePublisher` *(invoked via `BiologicalObjectsService`)*
    - `void publish(PubtatorResult.KbObjectItem item)`
- **Application Services:**
  - `com.biopatternsg.application.services.BiologicalObjectsService`
    - `int publishPubtatorObjects(List<PubtatorResult.KbObjectItem> objects)`
- **Delivery Adapter:** `PubmedController#generateKb` (`POST /pubmed/generate-kb`, executed asynchronously via `CompletableFuture.runAsync(...)` with `202 Accepted`; captures `userId` from `SessionUtils`).

## 3. Execution Flow
1. Retrieve all PMIDs for `pipelineId` via `pubtatorPmidReaderRepository.findPubmedIdsByPipelineId(pipelineId)`, filtering for numeric strings (`\\d+`) and deduplicating.
2. If no valid PMIDs exist, log a warning, report `PipelineSteps.BUILD_KNOWLEDGE_BASE` as `Status.COMPLETED` (with `null` metrics) to `config-and-control`, and return early.
3. Process all distinct PMIDs in parallel (`allPmids.parallelStream()`), tracking `successCount`, `notFoundCount`, and `errorCount` via `AtomicInteger`:
   1. Fetch the `PubtatorResult` by `pmid` via `pubtatorResultRepository.findByPmid(pmid)`. If `null`, increment `notFoundCount` and continue.
   2. Resolve `PubtatorResult.KnowledgeBase`:
      - If `pubtatorResult.hasKnowledgeBase()` is `true` (i.e., `knowledgeBase != null` and `knowledgeBase.objects()` is non-null and non-empty), reuse the cached `knowledgeBase` without calling `build-knowledge-base` or publishing to RabbitMQ.
      - Otherwise (cache miss: `knowledgeBase` is `null` or `knowledgeBase.objects()` is `null`/empty), call `buildKnowledgeBaseRepoWeb.generateKnowledgeBase(...)`, build `PubtatorResult.KnowledgeBase.from(events, synonyms, biotypes)`, cache it on the document via `pubtatorResultRepository.updateKnowledgeBase(pmid, knowledgeBase)`, and—when `knowledgeBase.objects()` is non-empty—publish each normalized `PubtatorObjectMessage` directly to RabbitMQ (`pubtator-objects-out` → `exchange-pubtator-objects` / `pubtator-objects-queue`) via `biologicalObjectsService.publishPubtatorObjects(knowledgeBase.objects())` inside a fault-isolated `try/catch` helper (`dispatchPubtatorBiologicalObjects`), logging sanitized errors without failing the PMID if RabbitMQ is unavailable.
   3. Upsert every event into `kb_events` via `kbEventRepository.upsert(new KbEvent(pipelineId, first, relation, second, List.of(pmid)))`.
   4. Persist KB objects (synonyms + biotypes) into `kb_objects` via `kbObjectRepository.saveKbObjectItems(pipelineId, knowledgeBase.objects())`.
   5. Increment `successCount`.
4. Clean up processed `pubmed_results` records for `pipelineId` via `pubmedResultRepository.deleteByPipelineId(pipelineId)`.
5. Notify `config-and-control` with `PipelineSteps.BUILD_KNOWLEDGE_BASE`, `Status.COMPLETED`, `userId`, and metrics (`kbEventsGenerated`, `pmidsProcessed`, `pmidsWithErrors`).
6. On any fatal uncaught exception at the outer level, log the sanitized error and report `Status.FAILED` to `config-and-control`.

## 4. Sequence Diagram
```mermaid
sequenceDiagram
    participant C as PubmedController
    participant UC as GenerateKbForPipelineUseCase
    participant PR as PubtatorPmidReaderRepository
    participant PTR as PubtatorResultRepository
    participant BKB as BuildKnowledgeBaseRepoWeb
    participant KER as KbEventRepository
    participant KOR as KbObjectRepository
    participant BOS as BiologicalObjectsService
    participant MQ as PubtatorObjectQueuePublisher
    participant PMR as PubmedResultRepository
    participant CC as ConfigAndControlRepository

    C->>UC: execute(pipelineId, userId) [async]
    UC->>PR: findPubmedIdsByPipelineId(pipelineId)
    PR-->>UC: List<String> (PMIDs)
    alt no valid numeric PMIDs
        UC->>CC: updateStep(pipelineId, BUILD_KNOWLEDGE_BASE, COMPLETED, userId, null)
    else valid PMIDs exist
        loop parallel per distinct PMID
            UC->>PTR: findByPmid(pmid)
            PTR-->>UC: PubtatorResult
            alt hasKnowledgeBase() == false (knowledgeBase is null or objects is empty)
                UC->>BKB: generateKnowledgeBase(pipelineId, pubtatorResult)
                BKB-->>UC: GenerateKbResult
                UC->>PTR: updateKnowledgeBase(pmid, knowledgeBase)
                opt knowledgeBase.objects not empty
                    UC->>BOS: publishPubtatorObjects(knowledgeBase.objects) [fault-isolated]
                    loop per valid KbObjectItem
                        BOS->>MQ: publish(item) -> exchange-pubtator-objects
                    end
                end
            end
            loop per KbEventItem
                UC->>KER: upsert(KbEvent)
            end
            UC->>KOR: saveKbObjectItems(pipelineId, knowledgeBase.objects)
        end
        UC->>PMR: deleteByPipelineId(pipelineId)
        UC->>CC: updateStep(pipelineId, BUILD_KNOWLEDGE_BASE, COMPLETED, userId, metrics)
    end
```

## 5. Exceptions, Caching, and Failure Scenarios
- **KB Caching (`pubtator_results`):** `PubtatorResult#hasKnowledgeBase()` returns `true` only when `knowledgeBase != null` and `knowledgeBase.objects()` is non-null and non-empty. Once a PMID's KB with objects is cached in `pubtator_results`, subsequent pipelines referencing the same PMID skip both `build-knowledge-base` and RabbitMQ (`exchange-pubtator-objects`) publishing while still persisting `kb_events` and `kb_objects` for the new `pipelineId`.
- **Per-PMID & Per-Event Isolation:** Exceptions for an individual PMID increment `errorCount` without aborting the rest of the pipeline; individual `kbEventRepository.upsert(...)` errors are logged without dropping remaining events.
- **RabbitMQ Publishing Fault Isolation:** `BiologicalObjectsServiceImpl#publishPubtatorObjects` skips `null`/blank items, isolates per-item publish failures without aborting remaining items, and logs a sanitized summary (`received`, `enqueued`, `skipped`, `failed`). Any uncaught exception is caught inside `dispatchPubtatorBiologicalObjects(pmid, objects)` and logged with `LogSanitizer.sanitize(...)`, ensuring `successCount`, `pubmed_results` cleanup, and `BUILD_KNOWLEDGE_BASE` completion are never impacted by RabbitMQ outages.
- **Fatal Failure Reporting:** Outer exceptions transition `BUILD_KNOWLEDGE_BASE` to `Status.FAILED` in `config-and-control`.
- **Log Sanitization:** `pipelineId`, `pmid`, biological object names, and exception messages are sanitized with `LogSanitizer.sanitize(...)` in log statements.
