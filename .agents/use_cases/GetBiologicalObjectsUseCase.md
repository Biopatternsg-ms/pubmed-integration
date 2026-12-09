# GetBiologicalObjectsUseCase

## Problem
Researchers and UI clients need to inspect a pipeline's biological objects along with both discovered `meshRoles` and user-curated `confirmedRoles`.

## Contracts
- **Inbound Port:** `GetBiologicalObjects` (`List<KbObject> execute(String pipelineId)`)
- **Outbound Ports:** `KbConfigRepository`, `KbObjectRepository`

## Flow
1. Validate non-blank `pipelineId`.
2. Verify `KbConfig` exists for `pipelineId`; otherwise throw `NoSuchElementException`.
3. Fetch all `KbObject`s via `KbObjectRepository.findAllByPipelineId`; throw `NoSuchElementException` if empty.

```mermaid
sequenceDiagram
    participant C as PubmedController
    participant UC as GetBiologicalObjectsUseCase
    participant Cfg as KbConfigRepository
    participant Obj as KbObjectRepository

    C->>UC: execute(pipelineId)
    UC->>Cfg: findByPipelineId(pipelineId)
    UC->>Obj: findAllByPipelineId(pipelineId)
    Obj-->>UC: List<KbObject>
    UC-->>C: List<KbObject>
```
