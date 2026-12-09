# FindRolesUseCase

## Problem
MeSH role discovery (`FIND_ROLES`) must run locally in `pubmed-integration` using `kb_configs`, `alignedResults`, `kb_events`, and `ontologies`, populating `meshRoles` and initializing `confirmedRoles` in `kb_objects`.

## Contracts
- **Inbound Port:** `FindRoles` (`void execute(FindRolesCommand command)`)
- **Outbound Ports:** `KbConfigRepository`, `AlignedResultRepository`, `KbEventRepository`, `KbObjectRepository`, `OntologiesRepository`, `ConfigAndControlRepository`

## Flow
1. Load `KbConfig` for `pipelineId`; if absent, report `FIND_ROLES = FAILED`.
2. Resolve `alignedObjects` from request or fallback to `AlignedResultRepository`.
3. Select candidate symbols according to `RestrictionLevel` (`VERY_RESTRICTED`, `RESTRICTED`, or `UNRESTRICTED`).
4. Query `OntologiesRepository` (`searchMeshId` + `checkAllTypes`) for active MeSH roles.
5. Persist `meshRoles` and initialize `confirmedRoles` (`meshRoles + biotypes`) via `KbObjectRepository.saveDiscoveredRoles`.
6. Report `FIND_ROLES = COMPLETED` (or `FAILED` on error) to `ConfigAndControlRepository`.

```mermaid
sequenceDiagram
    participant C as PubmedController
    participant UC as FindRolesUseCase
    participant Cfg as KbConfigRepository
    participant Ev as KbEventRepository
    participant Ont as OntologiesRepository
    participant Obj as KbObjectRepository
    participant CC as ConfigAndControlRepository

    C->>UC: execute(FindRolesCommand)
    UC->>Cfg: findByPipelineId(pipelineId)
    UC->>Ev: findByPipelineIdAndTerm / findByPipelineId
    UC->>Ont: searchMeshId + checkAllTypes
    UC->>Obj: saveDiscoveredRoles(pipelineId, meshRoles)
    UC->>CC: updateStep(FIND_ROLES, COMPLETED)
```
