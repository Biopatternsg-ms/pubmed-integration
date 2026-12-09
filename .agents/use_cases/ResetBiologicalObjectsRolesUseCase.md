# ResetBiologicalObjectsRolesUseCase

## Problem
Researchers need to restore `confirmedRoles` back to the default `meshRoles + biotypes` combination without re-querying `ontologies` and without altering `meshRoles`.

## Contracts
- **Inbound Port:** `ResetBiologicalObjectsRoles` (`void execute(String pipelineId)`)
- **Outbound Ports:** `KbConfigRepository`, `KbObjectRepository`

## Flow
1. Validate non-blank `pipelineId`.
2. Verify `KbConfig` and `KbObject`s exist for `pipelineId`; otherwise throw `NoSuchElementException`.
3. Call `KbObjectRepository.resetConfirmedRoles(pipelineId)` to restore `confirmedRoles` from stored `meshRoles` and `biotypes`.

```mermaid
sequenceDiagram
    participant C as PubmedController
    participant UC as ResetBiologicalObjectsRolesUseCase
    participant Cfg as KbConfigRepository
    participant Obj as KbObjectRepository

    C->>UC: execute(pipelineId)
    UC->>Cfg: findByPipelineId(pipelineId)
    UC->>Obj: findAllByPipelineId(pipelineId)
    UC->>Obj: resetConfirmedRoles(pipelineId)
```
