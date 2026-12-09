# GetKbConfigUseCase

## Problem
Callers need to retrieve the stored Knowledge Base configuration (`restrictionLevel`, audit timestamps) for a pipeline.

## Contracts
- **Inbound Port:** `GetKbConfig` (`KbConfig execute(String pipelineId)`)
- **Outbound Ports:** `KbConfigRepository`

## Flow
1. Validate non-blank `pipelineId`.
2. Query `KbConfigRepository.findByPipelineId(pipelineId)`.
3. Return `KbConfig` or throw `NoSuchElementException` if not found.

```mermaid
sequenceDiagram
    participant C as PubmedController
    participant UC as GetKbConfigUseCase
    participant Repo as KbConfigRepository

    C->>UC: execute(pipelineId)
    UC->>Repo: findByPipelineId(pipelineId)
    Repo-->>UC: Optional<KbConfig>
    UC-->>C: KbConfig
```
