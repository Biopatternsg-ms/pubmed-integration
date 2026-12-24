# Research: Sync PubTator Knowledge Base Objects to Biological Objects Catalog

**Feature**: `008-sync-pubtator-kb-objects`  
**Date**: 2026-12-23

## 1. Outbound REST Client Contract (`search-biological-objects`)

- **Decision**: Add `@POST @Path("biological-object/pubtator") @Consumes(MediaType.APPLICATION_JSON) void upsertPubtatorObjects(List<PubtatorBiologicalObjectRequest> requests)` to `BiologicalObjectsHttpClient` (`@RegisterRestClient(configKey = "biological-objects-api")`).
- **Rationale**:
  - `biological-objects-api` is already configured in `src/main/resources/application.properties` (`biological-objects-api/mp-rest/url=${BIOLOGICAL_OBJECTS:http://biological-objects:8080}`) with connect/read timeouts.
  - The target service (`services/search-biological-objects`, `BiologicalObjectController#upsertPubtatorObjects`) accepts a JSON array of `{ "name", "biotypes", "synonyms" }` and responds immediately with HTTP `202 Accepted` while running asynchronous deduplication, enrichment, and GO/MeSH tree construction.
  - Returning `void` in the MicroProfile REST Client ensures no JAX-RS `Response` object is ever left unclosed (Constitution Principle IV).
- **Alternatives considered**:
  - Returning `jakarta.ws.rs.core.Response` and inspecting status code: rejected unless explicitly needed, because `void` automatically handles 2xx responses cleanly without risk of resource leaks and throws `WebApplicationException` on non-2xx responses (which is caught by the fault-isolation boundary).
  - Creating a new REST client interface: rejected because `BiologicalObjectsHttpClient` already owns the `biological-objects-api` configuration key and all endpoints for `search-biological-objects`.

## 2. Biological Term Normalization Consistency

- **Decision**: Create `com.biopatternsg.infrastructure.mapper.BiologicalObjectsMapper` as a `public final` stateless utility class with `public static` null-safe methods (`kbObjectItemToPubtatorRequest`, `kbObjectItemListToPubtatorRequests`) reusing `com.biopatternsg.domain.util.BiologicalTermNormalizer.normalize(item.name())`.
- **Rationale**:
  - Reuses the canonical domain normalizer already used by `KbObjectRepositoryAdapter`, guaranteeing that `@PREFIX_SUFFIX` names (e.g., `@CHEMICAL_ATP`) and plain names are normalized identically between local `kb_objects` and the central catalog.
  - Preserves Constitution Principle V (stateless pure mappers with private constructor and zero CDI annotations).
  - Aligns field order (`name`, `biotypes`, `synonyms`) to the `search-biological-objects` contract (`PubtatorBiologicalObjectRequest`), avoiding accidental field swaps against `PubtatorResult.KbObjectItem` (`name`, `synonyms`, `biotypes`).
  - Filtering null/blank items and skipping the HTTP call in `QueryBiologicalObjectsImpl` when the mapped list is empty prevents unnecessary network calls.
- **Alternatives considered**:
  - Mapping inline inside `QueryBiologicalObjectsImpl`: rejected because Constitution Principle V requires dedicated stateless mappers under `infrastructure.mapper.*` and Principle IV requires low-complexity, easily testable helpers.
  - Sending raw `KbObjectItem` directly over HTTP: rejected because `KbObjectItem` is a domain model (coupling external JSON contract to domain violates Principle I) and raw `@PREFIX_SUFFIX` strings would pollute `search-biological-objects`.

## 3. Hexagonal Layer Wiring & Application Service Boundary

- **Decision**: Route dispatch through `GenerateKbForPipelineUseCase` -> `BiologicalObjectsService` (interface) -> `BiologicalObjectsServiceImpl` -> `BiologicalObjectsRepository` (outbound port) -> `BiologicalObjectsRepositoryAdapter` -> `QueryBiologicalObjects` -> `QueryBiologicalObjectsImpl` -> `BiologicalObjectsHttpClient`.
- **Rationale**:
  - Strictly satisfies Constitution Principles I, II, and III and passes all ArchUnit rules in `ArchitectureLayerTest`.
  - Matches the existing `BiologicalObjectsService` / `BiologicalObjectsRepository` pattern already established in `pubmed-integration` (e.g., `BuildPubmedPairsUseCase` injects `BiologicalObjectsService`).
  - `BiologicalObjectsServiceImpl` guards against `null`/empty input lists as an early no-op before calling the outbound port.
- **Alternatives considered**:
  - Injecting `BiologicalObjectsRepository` directly into `GenerateKbForPipelineUseCase`: rejected to keep biological-objects access unified through `BiologicalObjectsService` as required by the feature requirements and Principle II.

## 4. Fault Isolation & Log Injection Prevention

- **Decision**: Invoke `dispatchPubtatorBiologicalObjects(pmid, knowledgeBase.objects())` as a dedicated 2-parameter private helper in `GenerateKbForPipelineUseCase#processPmid` immediately after `kbObjectRepository.saveKbObjectItems(pipelineId, knowledgeBase.objects())`, wrapped in `try / catch (Exception e)` that logs with `LogSanitizer.sanitize(pmid)` and `LogSanitizer.sanitize(e.getMessage())` without rethrowing.
- **Rationale**:
  - Ensures that network errors, timeouts, or 5xx/4xx responses from `search-biological-objects` never increment `errorCount`, never skip `pubmed_results` cleanup, and never fail `BUILD_KNOWLEDGE_BASE`.
  - Complies with Constitution Principle IV (≤ 3 parameters on new helpers, CWE-117 log sanitization).
- **Alternatives considered**:
  - Letting exceptions propagate to `processPmid`'s outer `catch`: rejected because it would mark a valid PMID as failed (`errorCount++`) even though local `kb_events` and `kb_objects` were already persisted.
  - Dispatching asynchronously on a separate thread pool inside `pubmed-integration`: unnecessary because `processPmid` already runs inside `allPmids.parallelStream()` and `search-biological-objects` returns `202 Accepted` immediately.
