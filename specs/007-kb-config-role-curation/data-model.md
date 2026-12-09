# Data Model: Knowledge Base Configuration & Role Curation

**Feature**: `007-kb-config-role-curation` | **Date**: 2026-12-08

## 1. Domain Models (`com.biopatternsg.domain.model`)

### `KbConfig` (new `record`)
| Field | Type | Constraints / Notes |
|---|---|---|
| `id` | `String` | Persistence identifier (hex ObjectId string) |
| `pipelineId` | `String` | Required, non-blank, unique per pipeline |
| `restrictionLevel` | `RestrictionLevel` | Allowed for KB config: `RESTRICTED` or `VERY_RESTRICTED` |
| `updatedBy` | `String` | User identifier (`x-user-id`) |
| `createdAt` | `Instant` | Set on creation, preserved on update |
| `updatedAt` | `Instant` | Set on creation and every update |

### `KbObject` (updated `record`)
| Field | Type | Constraints / Notes |
|---|---|---|
| `name` | `String` | Biological object canonical name |
| `synonyms` | `List<String>` | Non-null (defaults to empty list) |
| `biotypes` | `List<String>` | Non-null (defaults to empty list) |
| `meshRoles` | `List<String>` | Roles discovered from MeSH ontology; initialized `[]` |
| `confirmedRoles` | `List<String>` | Curated or default-initialized roles; initialized `[]` |

### `BiologicalObject` (existing / aligned `record`)
Used by `GetBiologicalObjects` response mapping:
- `name` (`String`), `synonyms` (`List<String>`), `biotypes` (`List<String>`), `meshRoles` (`List<String>`), `confirmedRoles` (`List<String>`).

### `RoleEvaluationSummary` (new `record`)
- `rolesBySymbol` (`Map<String, List<String>>`)
- `foundMeshIds` (`int`)
- `entitiesWithActiveRoles` (`int`)

### `PipelineSteps` (updated `enum`)
Add enum constants:
- `CONFIGURE_KNOWLEDGE_BASE`
- `FIND_ROLES`
- `UPDATE_BIOLOGICAL_OBJECTS`

## 2. MongoDB Collections (`com.biopatternsg.infrastructure.mongo`)

### `KbConfigCollection` (`@MongoEntity(collection = "kb_configs")`)
| Field | MongoDB Type | Index / Notes |
|---|---|---|
| `id` | `ObjectId` | Inherited from `PanacheMongoEntity` |
| `pipelineId` | `String` | Unique index (`pipelineId`) |
| `restrictionLevel` | `String` | `"RESTRICTED"` \| `"VERY_RESTRICTED"` |
| `updatedBy` | `String` | From `x-user-id` |
| `createdAt` | `Instant` | ISO-8601 ISODate |
| `updatedAt` | `Instant` | ISO-8601 ISODate |

### `KbObjectCollection` (`@MongoEntity(collection = "kb_objects")`)
| Field | MongoDB Type | Notes |
|---|---|---|
| `id` | `ObjectId` | Inherited from `PanacheMongoEntity` |
| `pipelineId` | `String` | Pipeline scope |
| `name` | `String` | Object name |
| `synonyms` | `List<String>` | Synonym list |
| `biotypes` | `List<String>` | Normalized biotypes |
| `meshRoles` | `List<String>` | Replaces `roles`; populated by `FIND_ROLES` |
| `confirmedRoles` | `List<String>` | Replaces `roles`; populated by `FIND_ROLES`, updated by `UPDATE_BIOLOGICAL_OBJECTS`, restored by `Reset Roles` |

## 3. State Lifecycle Transitions (`meshRoles` & `confirmedRoles`)

| Stage / Operation | `meshRoles` | `confirmedRoles` |
|---|---|---|
| `BUILD_KNOWLEDGE_BASE` | `[]` | `[]` |
| `FIND_ROLES` (`POST /pubmed/find-roles`) | Populated with MeSH categories from `ontologies` | Initialized as union of `meshRoles` + normalized `biotypes` |
| `UPDATE_BIOLOGICAL_OBJECTS` (`PUT /pubmed/biological-objects/{pipelineId}`) | **Unchanged** | Overwritten with user's submitted roles per object name |
| `Reset Roles` (`POST /pubmed/biological-objects/{pipelineId}/reset`) | **Unchanged** | Restored as union of stored `meshRoles` + normalized `biotypes` (no `ontologies` call) |
