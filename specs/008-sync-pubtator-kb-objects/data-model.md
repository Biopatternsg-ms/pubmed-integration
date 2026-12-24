# Data Model: Sync PubTator Knowledge Base Objects to Biological Objects Catalog

**Feature**: `008-sync-pubtator-kb-objects`  
**Date**: 2026-12-23

## 1. Existing Domain Entities (Read-Only Input)

### `PubtatorResult.KbObjectItem`
- **Package**: `com.biopatternsg.domain.model` (existing Java `record`)
- **Fields**:
  - `name` (`String`): Raw biological entity name from Knowledge Base extraction (either plain term like `"IFNG"` or prefixed term like `"@CHEMICAL_ATP"`).
  - `synonyms` (`List<String>`): Raw synonym list associated with the biological entity.
  - `biotypes` (`List<String>`): Raw biotype labels associated with the biological entity.

### `BiologicalTermNormalizer.NormalizedTerm`
- **Package**: `com.biopatternsg.domain.util` (existing Java `record`)
- **Fields**:
  - `biotypePrefix` (`String`, nullable): Uppercased prefix extracted from `@PREFIX_SUFFIX`, or `null` for plain names.
  - `term` (`String`, nullable): Clean trimmed suffix for `@PREFIX_SUFFIX` (or full trimmed term if suffix is blank), or trimmed plain name.

## 2. New Infrastructure DTO (Outbound Contract)

### `PubtatorBiologicalObjectRequest`
- **Package**: `com.biopatternsg.infrastructure.adapters.dtos`
- **Type**: Immutable Java `record` (provides automatic explicit `toString()`, `equals()`, and `hashCode()`).
- **Fields** (ordered to match `search-biological-objects` contract):
  - `name` (`String`): Non-blank normalized biological object name.
  - `biotypes` (`List<String>`): Deduplicated, trimmed, uppercased biotype strings (order-preserving via `LinkedHashSet`, immutable list via `.toList()` / `List.copyOf(...)`). May be empty if no biotypes or prefix exist.
  - `synonyms` (`List<String>`): Non-empty list of trimmed non-blank synonym strings.

## 3. Normalization & Validation Rules (`BiologicalObjectsMapper`)

| Input Case | `name` | `biotypes` | `synonyms` | Included? |
| --- | --- | --- | --- | --- |
| `item == null` | — | — | — | Excluded |
| `item.name() == null` or `blank` | — | — | — | Excluded |
| Normalized `term == null` or `blank` | — | — | — | Excluded |
| `@PREFIX_SUFFIX` (e.g., `@CHEMICAL_ATP`, biotypes `["small_molecule", " chemical "]`, synonyms `["ignored"]`) | `"ATP"` (trimmed suffix) | `["CHEMICAL", "SMALL_MOLECULE"]` (`biotypePrefix` merged with trimmed uppercased `item.biotypes()`, deduplicated) | `["ATP"]` (`List.of(name)`, consistent with `KbObjectRepositoryAdapter`) | Included |
| Plain name with valid synonyms (e.g., `" IFNG "`, biotypes `["protein", " PROTEIN "]`, synonyms `[" IFNG ", " ", "IFN-GAMMA"]`) | `"IFNG"` (trimmed) | `["PROTEIN"]` (trimmed, uppercased, deduplicated) | `["IFNG", "IFN-GAMMA"]` (trimmed, non-blank, deduplicated) | Included |
| Plain name with `null`, empty, or all-blank synonyms | `"IFNG"` (trimmed) | Deduplicated trimmed uppercased `item.biotypes()` (or empty list) | `["IFNG"]` (fallback to `List.of(name)`) | Included |

## 4. Persistence & State Transitions

- **Local Persistence**: No schema changes to MongoDB collections (`kb_objects`, `pubtator_results`, `kb_events`).
- **Execution Order per PMID**:
  1. `pubtatorResultRepository.findByPmid(pmid)`
  2. `resolveKnowledgeBase(pipelineId, pmid, pubtatorResult)` (cached or via `build-knowledge-base`)
  3. `persistKbEvents(...)` (when `knowledgeBase.event()` is non-empty)
  4. `kbObjectRepository.saveKbObjectItems(pipelineId, knowledgeBase.objects())` (when `knowledgeBase.objects()` is non-empty)
  5. `dispatchPubtatorBiologicalObjects(pmid, knowledgeBase.objects())` (non-blocking; failures caught and logged with `LogSanitizer.sanitize`)
  6. `successCount.incrementAndGet()`
