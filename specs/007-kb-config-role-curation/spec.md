# Feature Specification: Knowledge Base Configuration & Role Curation

**Feature Branch**: `007-kb-config-role-curation`

**Created**: 2026-12-08

**Status**: Draft

**Input**: User description: "basado en \home\debian\nuevos-ms\SDD\pubmed-integration\Reorganizar pipeline"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Configure Knowledge Base Restriction Level (Priority: P1)

As a researcher or pipeline orchestrator, I want to save and retrieve the Knowledge Base restriction level (`RESTRICTED` or `VERY_RESTRICTED`) for a pipeline, so that `pubmed-integration` acts as the single source of truth for Knowledge Base configuration and notifies the pipeline orchestrator when configuration is complete.

**Why this priority**: Knowledge Base configuration is the prerequisite step for role discovery and downstream curation; without storing the restriction level and reporting completion, the pipeline cannot progress.

**Independent Test**: Can be fully tested by saving a restriction level for a pipeline, retrieving it back, updating it again for the same pipeline to verify idempotent upsert behavior, and confirming that the pipeline orchestrator receives the `CONFIGURE_KNOWLEDGE_BASE` completion notification with the restriction level metric.

**Acceptance Scenarios**:

1. **Given** a valid pipeline identifier, user identifier, and supported restriction level (`RESTRICTED` or `VERY_RESTRICTED`), **When** the user saves the Knowledge Base configuration for the first time, **Then** the system creates the configuration record with audit metadata (who updated it and timestamps), returns the saved configuration, and notifies the pipeline orchestrator that `CONFIGURE_KNOWLEDGE_BASE` is `COMPLETED` with the `Restriction Level` metric.
2. **Given** an existing Knowledge Base configuration for a pipeline, **When** the user saves a new restriction level for the same pipeline identifier, **Then** the existing configuration is updated idempotently (without creating duplicates) and the pipeline orchestrator is notified of the updated restriction level.
3. **Given** an existing Knowledge Base configuration for a pipeline, **When** a caller requests the configuration by pipeline identifier, **Then** the system returns the stored configuration including the restriction level and last update timestamp.
4. **Given** a pipeline identifier with no saved Knowledge Base configuration, **When** a caller requests the configuration, **Then** the system responds with a not-found error.

---

### User Story 2 - Discover Biological Object MeSH Roles Automatically (Priority: P1)

As a pipeline orchestrator, I want `pubmed-integration` to automatically discover MeSH biological roles for a pipeline's biological objects by consulting its local Knowledge Base data and the ontology service, so that role discovery no longer depends on the inferences service and preserves both raw MeSH roles and initial confirmed roles.

**Why this priority**: Moving role discovery into `pubmed-integration` eliminates cross-service coupling with `inferences` during Knowledge Base construction and establishes the dual-role model (`meshRoles` vs `confirmedRoles`).

**Independent Test**: Can be fully tested by configuring a restriction level for a pipeline with existing biological objects, events, and aligned results, triggering role discovery (with or without explicit aligned objects), and verifying that `meshRoles` is populated from the ontology service, `confirmedRoles` is initialized from `meshRoles` plus biotypes, and the pipeline orchestrator receives `FIND_ROLES` completion metrics.

**Acceptance Scenarios**:

1. **Given** a pipeline with a saved Knowledge Base configuration, biological objects, events, and aligned results, **When** role discovery is triggered asynchronously with a list of aligned objects (or with an empty/omitted list so local aligned results are used), **Then** the system immediately acknowledges acceptance, evaluates applicable objects and events according to the pipeline's `restrictionLevel` (`RESTRICTED` vs `VERY_RESTRICTED`), queries the ontology service for MeSH roles, stores the discovered roles in `meshRoles`, initializes `confirmedRoles` by unifying `meshRoles` with initial biotype mappings, and notifies the pipeline orchestrator that `FIND_ROLES` is `COMPLETED` with its metrics (`Restriction Level`, `Co-occurring Objects Found`, `Total Evaluated Objects`, `Roles Identified`, `MeSH IDs Found`, `Status`).
2. **Given** biological objects created during `BUILD_KNOWLEDGE_BASE`, **When** role discovery has not yet run, **Then** both `meshRoles` and `confirmedRoles` are empty lists.
3. **Given** a pipeline missing a Knowledge Base configuration or encountering an ontology service failure during asynchronous role discovery, **When** role discovery executes, **Then** the system reports `FIND_ROLES` as `FAILED` to the pipeline orchestrator.

---

### User Story 3 - Curate and Confirm Biological Object Roles (Priority: P2)

As a researcher, I want to view a pipeline's biological objects along with their discovered MeSH roles and confirmed roles, and submit my curated role selections, so that my confirmed roles are saved for downstream inference while the original MeSH roles remain preserved for traceability.

**Why this priority**: Researchers need to inspect and verify or adjust automatically discovered roles before downstream inference runs, without losing the original ontology evidence.

**Independent Test**: Can be fully tested by retrieving biological objects for a pipeline, submitting updated confirmed roles, and verifying that `confirmedRoles` reflects the user's selection, `meshRoles` remains unchanged, and the pipeline orchestrator receives `UPDATE_BIOLOGICAL_OBJECTS` completion metrics.

**Acceptance Scenarios**:

1. **Given** a pipeline with Knowledge Base configuration and biological objects, **When** a user requests the biological objects for that pipeline, **Then** the system returns each object's name, synonyms, biotypes, `meshRoles`, and `confirmedRoles`.
2. **Given** a pipeline with biological objects having populated `meshRoles`, **When** a user submits confirmed roles per object name, **Then** the system acknowledges the asynchronous update, overwrites only `confirmedRoles` on the matching biological objects while keeping `meshRoles` intact, and notifies the pipeline orchestrator that `UPDATE_BIOLOGICAL_OBJECTS` is `COMPLETED` with metrics (`totalBiologicalObjects`, `objectsWithRoles`, `totalRolesAssigned`, `statusMessage`).
3. **Given** a downstream consumer reading Knowledge Base data, **When** it queries the pipeline's biological objects, events, or aligned results, **Then** the biological objects payload includes both `meshRoles` and `confirmedRoles` in read-only form.

---

### User Story 4 - Reset Confirmed Roles to Default Mappings (Priority: P3)

As a researcher, I want to reset a pipeline's confirmed biological object roles back to the default combination of MeSH roles and biotype mappings without re-querying the ontology service, so that I can quickly discard manual edits and return to the baseline state.

**Why this priority**: Provides a fast, deterministic undo mechanism during curation without incurring external ontology calls or altering original MeSH discovery results.

**Independent Test**: Can be fully tested by modifying `confirmedRoles` for a pipeline's biological objects, triggering a reset, and verifying that `confirmedRoles` is restored from `meshRoles` and `biotypes` while `meshRoles` remains unchanged and no ontology call is made.

**Acceptance Scenarios**:

1. **Given** a pipeline whose biological objects have been manually curated, **When** the user triggers a role reset for that pipeline, **Then** the system recalculates `confirmedRoles` for each biological object from its stored `meshRoles` and `biotypes` without calling the ontology service and without modifying `meshRoles`.
2. **Given** a pipeline identifier with no Knowledge Base configuration or biological objects, **When** a user triggers a role reset, **Then** the system returns a not-found error.

---

### Edge Cases

- What happens when a user submits an empty or blank pipeline identifier, missing user identifier, or an unsupported `restrictionLevel` (anything other than `RESTRICTED` or `VERY_RESTRICTED`)? The system rejects the request with a validation error before modifying state or notifying the orchestrator.
- What happens when `FIND_ROLES` is triggered without `alignedObjects` (null or empty)? The system automatically falls back to reading aligned objects from the pipeline's stored alignment results.
- What happens when `FIND_ROLES` finds no MeSH roles in the ontology service for a particular biological object? That object's `meshRoles` remains empty (`[]`), and its `confirmedRoles` is initialized from its `biotypes` mapping (if any).
- What happens when `UPDATE_BIOLOGICAL_OBJECTS` includes an object name that does not exist in the pipeline's stored biological objects, or omits some existing objects? Matching objects have their `confirmedRoles` updated, unmentioned objects retain their current `confirmedRoles`, and reported completion metrics reflect the actual stored objects and assigned roles.
- What happens when `GET` biological objects is called for a pipeline that has no Knowledge Base configuration or no biological objects? The system returns a not-found error.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST store Knowledge Base configuration per pipeline (`pipelineId`, `restrictionLevel` limited to `RESTRICTED` or `VERY_RESTRICTED`, `updatedBy`, `createdAt`, `updatedAt`) with at most one configuration per pipeline identifier.
- **FR-002**: System MUST support idempotent creation or update (upsert) of a pipeline's Knowledge Base configuration and retrieval of that configuration by pipeline identifier.
- **FR-003**: System MUST notify the pipeline orchestration service when Knowledge Base configuration is saved, reporting step `CONFIGURE_KNOWLEDGE_BASE` as `COMPLETED` with the `Restriction Level` metric.
- **FR-004**: System MUST maintain two distinct role lists on every biological object: `meshRoles` (roles discovered automatically from the MeSH ontology) and `confirmedRoles` (roles confirmed by the user or initialized by default).
- **FR-005**: System MUST initialize both `meshRoles` and `confirmedRoles` as empty lists when biological objects are created during `BUILD_KNOWLEDGE_BASE`.
- **FR-006**: System MUST provide an asynchronous role discovery operation (`FIND_ROLES`) that accepts a pipeline identifier and an optional list of aligned objects (falling back to stored aligned results when omitted or empty), reads the pipeline's `restrictionLevel`, filters applicable co-occurring objects and events accordingly, queries the ontology service for MeSH roles, persists `meshRoles`, initializes `confirmedRoles` from `meshRoles` plus biotype mappings, and reports `FIND_ROLES` as `COMPLETED` (with `Restriction Level`, `Co-occurring Objects Found`, `Total Evaluated Objects`, `Roles Identified`, `MeSH IDs Found`, `Status`) or `FAILED` to the pipeline orchestrator.
- **FR-007**: System MUST provide a retrieval operation returning a pipeline's biological objects with their `name`, `synonyms`, `biotypes`, `meshRoles`, and `confirmedRoles`, returning a not-found error if configuration or objects do not exist for the pipeline.
- **FR-008**: System MUST provide an asynchronous role confirmation operation (`UPDATE_BIOLOGICAL_OBJECTS`) that updates `confirmedRoles` on the pipeline's biological objects according to the user's submitted map without modifying `meshRoles`, and notifies the pipeline orchestrator that `UPDATE_BIOLOGICAL_OBJECTS` is `COMPLETED` with metrics (`totalBiologicalObjects`, `objectsWithRoles`, `totalRolesAssigned`, `statusMessage`).
- **FR-009**: System MUST provide a role reset operation that restores `confirmedRoles` on a pipeline's biological objects from their stored `meshRoles` and `biotypes` without modifying `meshRoles` and without calling the ontology service.
- **FR-010**: System MUST require user identification on all configuration, role discovery, role update, and role reset operations, and validate required inputs before starting synchronous or asynchronous execution.
- **FR-011**: System MUST expose `meshRoles` and `confirmedRoles` on its existing read-only biological object query endpoints alongside events and aligned results so downstream consumers can read Knowledge Base state without mutating it.

### Key Entities

- **Knowledge Base Configuration**: Represents the restriction settings for a pipeline's Knowledge Base, uniquely identified by `pipelineId`, holding `restrictionLevel` (`RESTRICTED` or `VERY_RESTRICTED`), `updatedBy`, `createdAt`, and `updatedAt`.
- **Biological Object**: Represents a biological entity in a pipeline's Knowledge Base, holding `pipelineId`, `name`, `synonyms`, `biotypes`, `meshRoles` (ontology-discovered roles), and `confirmedRoles` (curated/default roles).
- **Knowledge Base Event & Aligned Results**: Existing pipeline-scoped biological co-occurrence events and aligned object sets used locally during role discovery and exposed read-only to downstream consumers.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of Knowledge Base configuration, role discovery, role curation, and role reset operations execute within `pubmed-integration` with zero runtime dependency on the `inferences` service.
- **SC-002**: Saving a Knowledge Base configuration completes synchronously and reports `CONFIGURE_KNOWLEDGE_BASE` completion to the pipeline orchestrator on 100% of valid requests, without creating duplicate configuration records on repeated saves for the same pipeline.
- **SC-003**: Across all lifecycle operations (`FIND_ROLES`, `UPDATE_BIOLOGICAL_OBJECTS`, and `Reset Roles`), original `meshRoles` traceability is preserved on 100% of biological objects after curation or reset.
- **SC-004**: Role reset restores `confirmedRoles` for all biological objects of a pipeline in a single operation with zero external calls to the ontology service.
- **SC-005**: All new and updated capabilities pass automated unit tests and architecture/documentation governance checks with zero violations.

## Assumptions

- No historical production data exists in Knowledge Base collections, so schema additions (`meshRoles`, `confirmedRoles`, and Knowledge Base configuration records) can be applied cleanly without data migration scripts.
- The external ontology service is reachable via configuration and provides the same MeSH role lookup contract previously consumed by `inferences`.
- Existing pipeline orchestration (`config-and-control`) supports receiving step status updates for `CONFIGURE_KNOWLEDGE_BASE`, `FIND_ROLES`, and `UPDATE_BIOLOGICAL_OBJECTS`.
- Downstream consumers (such as `inferences`) will consume `meshRoles` and `confirmedRoles` in read-only mode via the existing Knowledge Base query endpoints.
