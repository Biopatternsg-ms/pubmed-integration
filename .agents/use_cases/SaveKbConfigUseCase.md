# SaveKbConfigUseCase

## Problem
Knowledge Base configuration (`restrictionLevel`) must be persisted in `pubmed-integration` (`kb_configs`) and reported to `config-and-control` as the `CONFIGURE_KNOWLEDGE_BASE` pipeline step.

## Contracts
- **Inbound Port:** `SaveKbConfig` (`KbConfigSaveResult execute(SaveKbConfigCommand command)`)
- **Outbound Ports:** `KbConfigRepository`, `ConfigAndControlRepository`

## Flow
1. Validate non-blank `pipelineId`, non-blank `userId`, and `restrictionLevel` in `{RESTRICTED, VERY_RESTRICTED}`.
2. Upsert `KbConfig` in `kb_configs` via `KbConfigRepository`.
3. Report `CONFIGURE_KNOWLEDGE_BASE = COMPLETED` with `Restriction Level` metric to `ConfigAndControlRepository`.

```mermaid
sequenceDiagram
    participant C as PubmedController
    participant UC as SaveKbConfigUseCase
    participant Repo as KbConfigRepository
    participant CC as ConfigAndControlRepository

    C->>UC: execute(SaveKbConfigCommand)
    UC->>Repo: upsert(KbConfig)
    Repo-->>UC: KbConfigSaveResult(config, created)
    UC->>CC: updateStep(CONFIGURE_KNOWLEDGE_BASE, COMPLETED)
    UC-->>C: KbConfigSaveResult
```
