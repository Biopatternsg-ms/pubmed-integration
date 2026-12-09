# Quickstart Validation Guide: Knowledge Base Configuration & Role Curation

**Feature**: `007-kb-config-role-curation`

## Prerequisites

- Java 21 and Maven wrapper (`./mvnw`)
- MongoDB, `config-and-control`, and `ontologies` services running (for end-to-end integration checks)

## Automated Build & Governance Verification

1. Compile and refresh classes:
   ```bash
   ./mvnw clean compile
   ```
2. Verify Hexagonal Architecture and Use Case documentation governance:
   ```bash
   ./mvnw test -Dtest=ArchitectureLayerTest,DocumentationGovernanceTest
   ```
3. Run the full unit test suite (including `SaveKbConfigUseCaseTest`, `GetKbConfigUseCaseTest`, `FindRolesUseCaseTest`, `GetBiologicalObjectsUseCaseTest`, `UpdateBiologicalObjectsUseCaseTest`, `ResetBiologicalObjectsRolesUseCaseTest`):
   ```bash
   ./mvnw test
   ```

## End-to-End Functional Scenarios

Refer to [kb-config-and-roles-openapi.yaml](contracts/kb-config-and-roles-openapi.yaml) and [data-model.md](data-model.md) for payload schemas and field lifecycle rules.

1. **Upsert & Retrieve KB Config**:
   - Send `POST /pubmed/kb-config` with `x-user-id` and `{ "pipelineId": "<id>", "restrictionLevel": "RESTRICTED" }` → expect `201 Created` (then `200 OK` on repeat) and `CONFIGURE_KNOWLEDGE_BASE = COMPLETED` reported to `config-and-control`.
   - Send `GET /pubmed/kb-config/<id>` → expect `200 OK` with stored `restrictionLevel` and `updatedAt` (or `404` for unknown pipeline).
2. **Discover MeSH Roles (`FIND_ROLES`)**:
   - Send `POST /pubmed/find-roles` with `x-user-id` and `{ "pipelineId": "<id>" }` → expect `202 Accepted`, `meshRoles` populated from `ontologies`, `confirmedRoles` initialized from `meshRoles` + `biotypes`, and `FIND_ROLES = COMPLETED` metrics reported to `config-and-control`.
3. **Curate & Confirm Roles (`UPDATE_BIOLOGICAL_OBJECTS`)**:
   - Send `GET /pubmed/biological-objects/<id>` → expect `200 OK` with `meshRoles` and `confirmedRoles`.
   - Send `PUT /pubmed/biological-objects/<id>` with `x-user-id` and `roles` map → expect `202 Accepted`, only `confirmedRoles` updated (`meshRoles` unchanged), and `UPDATE_BIOLOGICAL_OBJECTS = COMPLETED` reported to `config-and-control`.
4. **Reset Roles**:
   - Send `POST /pubmed/biological-objects/<id>/reset` with `x-user-id` → expect `200 OK`, `confirmedRoles` restored from `meshRoles` + `biotypes`, `meshRoles` unchanged, and zero calls to `ontologies`.
