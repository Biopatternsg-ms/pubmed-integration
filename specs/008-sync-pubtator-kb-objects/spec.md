# Feature Specification: Sync PubTator Knowledge Base Objects to Biological Objects Catalog

**Feature Branch**: `008-sync-pubtator-kb-objects`

**Created**: 2026-12-23

**Status**: Draft

**Input**: User description: "basado en /home/yacson/Proyectos/biopatternsg-ms/SDD/pubmed-integrations/07-sync-pubtator-kb-objects-to-biological-objects"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Dispatch Extracted Biological Objects to the Central Catalog (Priority: P1)

As a researcher and platform operator, I want biological objects extracted during Knowledge Base generation for each publication to be automatically dispatched to the central biological objects catalog after being saved locally, so that newly discovered biological entities are deduplicated, enriched, and indexed into Gene Ontology and MeSH hierarchies without manual intervention.

**Why this priority**: Persisting extracted biological objects only locally leaves the central biological objects catalog incomplete and prevents ontology hierarchy enrichment. Synchronizing them during Knowledge Base generation delivers the core value of this feature.

**Independent Test**: Can be fully tested by running Knowledge Base generation for a pipeline with publications containing extracted biological objects (covering both freshly generated and previously cached Knowledge Base results) and verifying that the biological objects are persisted locally first and then dispatched to the central biological objects catalog.

**Acceptance Scenarios**:

1. **Given** a publication being processed during Knowledge Base generation whose newly extracted Knowledge Base contains one or more biological objects, **When** the system finishes saving those biological objects locally for the pipeline, **Then** it dispatches the biological objects to the central biological objects catalog for asynchronous processing.
2. **Given** a publication whose Knowledge Base was previously cached and contains one or more biological objects, **When** Knowledge Base generation processes that publication, **Then** the system saves the biological objects locally for the pipeline and dispatches them to the central biological objects catalog.
3. **Given** a publication whose Knowledge Base contains no biological objects, **When** Knowledge Base generation processes that publication, **Then** the system does not send any request to the central biological objects catalog.

---

### User Story 2 - Normalize Biological Object Terms Before Dispatch (Priority: P1)

As a platform operator, I want biological objects to be normalized and cleaned before they are dispatched to the central biological objects catalog, so that prefixed identifiers, inconsistent casing, duplicate biotypes, empty synonyms, and blank entries never pollute the catalog or cause unnecessary requests.

**Why this priority**: Raw biological object terms extracted from literature annotations can contain prefixed identifiers (such as `@CHEMICAL_ATP`), inconsistent whitespace/casing, or empty fields. Normalization ensures data consistency between the local Knowledge Base store and the central catalog.

**Independent Test**: Can be fully tested by submitting sets of raw biological objects containing prefixed names, plain names, mixed-case/duplicate biotypes, missing synonyms, and blank/null entries, and verifying the exact normalized payload produced and that an all-invalid batch skips dispatch entirely.

**Acceptance Scenarios**:

1. **Given** a biological object with a prefixed identifier name (format `@PREFIX_SUFFIX`, such as `@CHEMICAL_ATP`) and optional existing biotypes, **When** the object is prepared for dispatch, **Then** the clean suffix (`ATP`) is sent as the name, the uppercased prefix (`CHEMICAL`) is merged with the trimmed, uppercased, and deduplicated existing biotypes, and the synonyms list contains only the clean name (`["ATP"]`).
2. **Given** a biological object with a plain name, non-blank synonyms, and biotypes with extra whitespace or mixed casing, **When** the object is prepared for dispatch, **Then** the trimmed name is sent, non-blank trimmed synonyms are preserved, and biotypes are trimmed, uppercased, and deduplicated.
3. **Given** a biological object with a plain name and no valid (non-blank) synonyms, **When** the object is prepared for dispatch, **Then** the synonyms list falls back to a single entry containing the trimmed name.
4. **Given** a list of biological objects containing null items or items whose normalized name is blank, **When** the batch is prepared for dispatch, **Then** invalid items are excluded, and if no valid items remain, no dispatch is made to the central catalog.

---

### User Story 3 - Isolate Catalog Failures from Knowledge Base Generation (Priority: P2)

As a researcher running a Knowledge Base generation pipeline, I want temporary unavailability or errors in the central biological objects catalog to be handled gracefully without failing my pipeline, so that local Knowledge Base construction still completes and remains usable.

**Why this priority**: Enriching the central catalog is a non-blocking downstream synchronization step; a transient catalog outage must not abort Knowledge Base generation or discard valid locally persisted Knowledge Base results.

**Independent Test**: Can be fully tested by simulating an error or timeout from the central biological objects catalog during publication processing and verifying that the publication is still counted as successful, intermediate publication data is cleaned up, the pipeline step completes normally, and a sanitized error message is recorded.

**Acceptance Scenarios**:

1. **Given** a publication with valid biological objects during Knowledge Base generation, **When** dispatching to the central biological objects catalog fails with an error or timeout, **Then** the system catches the failure, logs the publication identifier and error details safely without allowing log injection, still counts the publication as successfully processed, performs normal cleanup, and completes the Knowledge Base generation step without marking it as failed.
2. **Given** an error message or publication identifier containing line-break control characters during a failed catalog dispatch, **When** the system logs the failure, **Then** those control characters are sanitized before writing to the log.

---

### Edge Cases

- What happens when a pipeline has no publications to process during Knowledge Base generation? The system performs no catalog dispatch and completes normally.
- What happens when a publication's extracted Knowledge Base has a null or empty biological objects list? The system skips both local biological object persistence and central catalog dispatch for that publication.
- What happens when a publication's biological objects list is non-empty, but every item is null or normalizes to a blank name? After normalization produces an empty batch, the system skips the catalog dispatch without error.
- What happens when a biological object contains duplicate biotypes in different cases or with leading/trailing spaces (e.g., `" protein "` and `"PROTEIN"`)? Biotypes are trimmed, uppercased, and deduplicated so each biotype appears once.
- What happens when a prefixed term (`@PREFIX_SUFFIX`) has existing synonyms in the source item? Consistent with local storage rules, the dispatched synonyms list contains only the clean suffix name.
- What happens when the central biological objects catalog rejects or fails to respond for one publication in a multi-publication pipeline? Only the catalog dispatch for that publication is logged as an error; all remaining publications continue to be processed and dispatched normally, and the overall pipeline Knowledge Base generation succeeds.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: During Knowledge Base generation for each publication, after saving extracted biological objects locally, the system MUST dispatch those biological objects to the central biological objects catalog when the list is non-empty.
- **FR-002**: The system MUST dispatch biological objects to the central catalog for both freshly extracted Knowledge Base results and previously cached Knowledge Base results.
- **FR-003**: The system MUST NOT invoke the central biological objects catalog when the publication list is empty, when a publication has no biological objects, or when normalization yields zero valid biological objects.
- **FR-004**: Before dispatch, the system MUST normalize every biological object entry, discarding null entries and entries whose normalized name is null or blank.
- **FR-005**: For biological objects with a `@PREFIX_SUFFIX` name format, the system MUST dispatch the clean suffix as the object name, merge the uppercased prefix with the item's trimmed, uppercased, and deduplicated biotypes, and set synonyms to a single-element list containing the clean name.
- **FR-006**: For biological objects with a plain name (without `@PREFIX_`), the system MUST dispatch the trimmed name, preserve trimmed non-blank synonyms (falling back to a single-element list containing the trimmed name when no valid synonyms exist), and dispatch trimmed, uppercased, and deduplicated biotypes.
- **FR-007**: Each dispatched biological object MUST include its normalized name, biotypes, and synonyms matching the central catalog's expected batch ingestion contract.
- **FR-008**: The system MUST isolate central catalog dispatch failures from Knowledge Base generation so that any error or timeout during dispatch is caught without failing the publication, incrementing pipeline error counts, skipping post-processing cleanup, or failing the `BUILD_KNOWLEDGE_BASE` pipeline step.
- **FR-009**: Whenever a catalog dispatch failure is logged, the system MUST sanitize untrusted or external values (including publication identifiers and exception messages) to prevent log injection.

### Key Entities

- **Knowledge Base Biological Object**: A biological entity extracted for a publication during Knowledge Base generation, characterized by a raw name (plain or `@PREFIX_SUFFIX`), a list of synonyms, and a list of biotypes.
- **Normalized Catalog Biological Object**: A clean, standardized biological entity prepared for batch ingestion by the central biological objects catalog, containing a non-blank `name`, deduplicated uppercase `biotypes`, and at least one non-blank `synonyms` entry.
- **Pipeline Knowledge Base Generation Run**: The pipeline execution step (`BUILD_KNOWLEDGE_BASE`) that processes each publication in a pipeline, persists extracted Knowledge Base events and biological objects locally, dispatches biological objects to the central catalog, and reports step completion metrics.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of publications with at least one valid extracted biological object (across both fresh and cached Knowledge Base generation paths) dispatch their normalized biological objects to the central catalog immediately after local persistence.
- **SC-002**: 100% of dispatched biological objects conform to normalization rules: zero blank names, zero duplicate or unstandardized biotypes, and at least one valid synonym per object.
- **SC-003**: 0 unnecessary requests are sent to the central biological objects catalog when a publication has no biological objects or when all entries are filtered out during normalization.
- **SC-004**: 100% of Knowledge Base generation runs still complete successfully and accurately record local Knowledge Base data when the central biological objects catalog is unreachable or returns an error, with zero increase in pipeline error counts.
- **SC-005**: 100% of logged failure messages from catalog dispatch sanitize external identifiers and error text against newline/control-character injection.

## Assumptions

- The central biological objects catalog already provides an asynchronous batch ingestion capability for PubTator biological objects and requires no changes as part of this feature.
- Biological objects are dispatched per processed publication at the end of publication processing; cross-pipeline aggregation or cross-publication deduplication prior to dispatch is out of scope for this iteration.
- Existing communication timeout settings for the biological objects catalog are sufficient; dedicated retry queues, dead-letter queues, or circuit breakers are out of scope.
- Downstream deduplication against the global catalog, enrichment, and Gene Ontology / MeSH tree construction are handled asynchronously by the biological objects catalog once a batch is accepted.
