# UpdateBiologicalObjectsUseCase

## Problem
User-confirmed biological object roles must be persisted in `confirmedRoles` without altering `meshRoles`, and `UPDATE_BIOLOGICAL_OBJECTS` progress must be reported to `config-and-control`.

## Contracts
- **Inbound Port:** `UpdateBiologicalObjects` (`void execute(UpdateBiologicalObjectsCommand command)`)
- **Outbound Ports:** `KbObjectRepository`, `ConfigAndControlRepository`

## Flow
1. Validate `pipelineId` and `roles` map.
2. Update `confirmedRoles` via `KbObjectRepository.updateConfirmedRoles` (preserving `meshRoles`).
3. Compute metrics (`totalBiologicalObjects`, `objectsWithRoles`, `totalRolesAssigned`, `statusMessage`) and report `UPDATE_BIOLOGICAL_OBJECTS = COMPLETED` (or `FAILED`) to `ConfigAndControlRepository`.

```mermaid
sequenceDiagram
    participant C as PubmedController
    participant UC as UpdateBiologicalObjectsUseCase
    participant Obj as KbObjectRepository
    participant CC as ConfigAndControlRepository

    C->>UC: execute(UpdateBiologicalObjectsCommand)
    UC->>Obj: updateConfirmedRoles(pipelineId, roles)
    UC->>CC: updateStep(UPDATE_BIOLOGICAL_OBJECTS, COMPLETED)
```
