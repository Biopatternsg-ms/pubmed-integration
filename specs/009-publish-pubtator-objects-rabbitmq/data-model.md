# Data Model: Publish PubTator Knowledge Base Objects Directly to Message Queue

**Feature**: `009-publish-pubtator-objects-rabbitmq`
**Date**: 2026-12-24

## 1. Domain Entities (Existing — Unchanged)

### `PubtatorResult.KbObjectItem`
- **Package**: `com.biopatternsg.domain.model` (nested record inside `PubtatorResult`)
- **Fields**:
  - `name` (`String`): Raw biological object name extracted from KB generation (plain term or `@PREFIX_SUFFIX` format).
  - `synonyms` (`List<String>`): Optional raw synonym list.
  - `biotypes` (`List<String>`): Optional raw biotype list.
- **Role**: Input domain value passed from `GenerateKbForPipelineUseCase` → `BiologicalObjectsService` → `PubtatorObjectQueuePublisher`.

## 2. Infrastructure Message DTO (New — Replaces `PubtatorBiologicalObjectRequest`)

### `PubtatorObjectMessage`
- **Package**: `com.biopatternsg.infrastructure.adapters.dtos`
- **Type**: Immutable Java `record` (automatically provides explicit `toString()`, `equals()`, `hashCode()`)
- **Fields**:
  - `name` (`String`): Required, non-blank, normalized biological entity name.
  - `biotypes` (`List<String>`): Non-null immutable list of trimmed, uppercased, deduplicated biotypes (`[]` if none).
  - `synonyms` (`List<String>`): Non-null immutable list of trimmed, deduplicated synonyms (defaults to `[name]` when empty or when a `@PREFIX_` prefix was stripped).
- **Compact Constructor Invariants**:
  - `biotypes`: `null` → `List.of()`; otherwise filters out `null` elements via `.stream().filter(Objects::nonNull).toList()`.
  - `synonyms`: `null` → `List.of()`; otherwise filters out `null` elements via `.stream().filter(Objects::nonNull).toList()`.

## 3. Normalization & Validation Rules (`BiologicalObjectsMapper`)

Mapping function: `BiologicalObjectsMapper.kbObjectItemToPubtatorMessage(PubtatorResult.KbObjectItem item)`

| Input Condition | Resulting `name` | Resulting `biotypes` | Resulting `synonyms` | Disposition |
|---|---|---|---|---|
| `item == null` or `item.name()` is null/blank | — | — | — | Returns `null` (`skipped`) |
| `BiologicalTermNormalizer.normalize(item.name()).term()` is null/blank | — | — | — | Returns `null` (`skipped`) |
| `@PREFIX_SUFFIX` format (e.g., `@CHEMICAL_ATP`) | Clean trimmed suffix (`"ATP"`) | Uppercased prefix (`"CHEMICAL"`) merged with trimmed, uppercased, deduplicated `item.biotypes()` | `[cleanName]` (`["ATP"]`) | Valid (`enqueued` / `failed`) |
| Plain name with non-blank `item.synonyms()` | Trimmed name | Trimmed, uppercased, deduplicated `item.biotypes()` (`[]` if none) | Trimmed, deduplicated non-blank `item.synonyms()` | Valid (`enqueued` / `failed`) |
| Plain name with null/empty/blank-only `item.synonyms()` | Trimmed name | Trimmed, uppercased, deduplicated `item.biotypes()` (`[]` if none) | `[cleanName]` | Valid (`enqueued` / `failed`) |

## 4. Operational Accounting (Per-Publication Publish Run)

Tracked locally within `BiologicalObjectsServiceImpl#publishPubtatorObjects(List<PubtatorResult.KbObjectItem> objects)`:

- `received`: Total elements in the input list (`objects.size()`).
- `enqueued`: Count of valid items successfully acknowledged by `PubtatorObjectQueuePublisher#publish(item)` (returned as the method's `int` result).
- `skipped`: Count of `null` items or items whose raw/normalized name is blank.
- `failed`: Count of valid items for which `PubtatorObjectQueuePublisher#publish(item)` threw an exception.
- **Invariant**: `received == enqueued + skipped + failed`.

## 5. Cache-State Trigger Flow

```text
PubtatorResult (loaded by pmid)
  ├── hasKnowledgeBase() == true  (cache hit)  ──► Reuse cached KB ──► Do NOT publish to RabbitMQ
  └── hasKnowledgeBase() == false (cache miss) ──► Call build-knowledge-base
                                                ──► Save KB on pubtator_results
                                                ──► If objects non-empty:
                                                    publishPubtatorObjects(objects) [fault-isolated]
                                                    └── For each valid item: publish 1 PubtatorObjectMessage
```

## 6. Removed Entities

- `PubtatorBiologicalObjectRequest` (`com.biopatternsg.infrastructure.adapters.dtos`) — deleted once all references are migrated to `PubtatorObjectMessage`.
