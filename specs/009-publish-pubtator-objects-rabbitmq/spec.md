# Feature Specification: Publish PubTator Knowledge Base Objects Directly to Message Queue

**Feature Branch**: `009-publish-pubtator-objects-rabbitmq`

**Created**: 2026-12-24

**Status**: Draft

**Input**: User description: "basado en /home/yacson/Proyectos/biopatternsg-ms/SDD/pubmed-integrations/08-publish-pubtator-objects-to-rabbitmq"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Publish Freshly Extracted Biological Objects Directly to the Queue (Priority: P1)

As a platform operator and researcher, I want biological objects extracted from freshly generated publication Knowledge Bases to be published directly to the asynchronous biological objects message queue, so that the pipeline is decoupled from the central catalog's synchronous availability and avoids an unnecessary intermediate network hop.

**Why this priority**: Direct asynchronous publishing eliminates tight runtime coupling during Knowledge Base generation and removes redundant forwarding logic, delivering the core architectural and operational value of this feature.

**Independent Test**: Can be fully tested by executing Knowledge Base generation for publications with freshly extracted Knowledge Bases and publications with previously cached Knowledge Bases, then verifying that only freshly extracted biological objects are published individually to the biological objects message queue and that no synchronous write call is sent to the central catalog.

**Acceptance Scenarios**:

1. **Given** a publication whose Knowledge Base is freshly generated (cache miss) and contains one or more valid biological objects, **When** Knowledge Base generation processes that publication, **Then** each valid normalized biological object is published as an individual message directly to the biological objects message queue.
2. **Given** a publication whose Knowledge Base was previously cached (cache hit), **When** Knowledge Base generation processes that publication, **Then** no biological objects are re-published to the biological objects message queue.
3. **Given** a publication whose freshly generated Knowledge Base contains no biological objects, **When** Knowledge Base generation processes that publication, **Then** zero messages are published to the biological objects message queue.

---

### User Story 2 - Normalize and Validate Each Biological Object Before Publishing (Priority: P1)

As a platform operator, I want every biological object to be normalized and validated before it is published to the message queue, so that downstream catalog ingestion always receives clean, standardized, deduplicated entity messages without blank or malformed entries.

**Why this priority**: Downstream catalog enrichment depends on receiving a consistent, standardized schema per message; skipping invalid entries and normalizing names, biotypes, and synonyms prevents queue pollution and consumer failures.

**Independent Test**: Can be fully tested by passing biological object lists containing prefixed names, plain names, mixed-case/duplicate biotypes, missing or whitespace-only synonyms, and null/blank entries, then verifying the exact normalized payload published for each valid object and confirming invalid items are skipped.

**Acceptance Scenarios**:

1. **Given** a biological object with a prefixed identifier name (format `@PREFIX_SUFFIX`, such as `@CHEMICAL_ATP`) and optional existing biotypes, **When** the object is prepared for publishing, **Then** the published message contains the clean suffix (`ATP`) as `name`, the uppercased prefix (`CHEMICAL`) merged with trimmed, uppercased, deduplicated existing `biotypes`, and `synonyms` set to a single-element list containing the clean name (`["ATP"]`).
2. **Given** a biological object with a plain name, non-blank synonyms, and biotypes containing extra whitespace or mixed casing, **When** the object is prepared for publishing, **Then** the published message contains the trimmed `name`, trimmed and deduplicated `synonyms`, and trimmed, uppercased, deduplicated `biotypes`.
3. **Given** a biological object with a plain name and no valid (non-blank) synonyms, **When** the object is prepared for publishing, **Then** the published message defaults `synonyms` to a single-element list containing the trimmed `name`.
4. **Given** a list containing null entries or biological objects whose normalized name is blank, **When** the list is processed for publishing, **Then** invalid items are skipped cleanly without publishing any message for them.

---

### User Story 3 - Isolate Publishing Failures and Track Delivery Outcomes (Priority: P2)

As a researcher running a Knowledge Base generation pipeline, I want publishing failures on individual objects or a temporary message broker outage to be isolated and safely logged with clear outcome counts, so that remaining objects are still published and my Knowledge Base generation pipeline never fails due to downstream messaging issues.

**Why this priority**: Publishing biological objects for central catalog enrichment is a non-blocking downstream synchronization step; per-item and pipeline-level fault isolation guarantees resilient pipeline completion and clear operational visibility.

**Independent Test**: Can be fully tested by simulating a publish failure on one item within a multi-item list and by simulating a complete broker failure during Knowledge Base generation, verifying that remaining items still publish, summary counts (`received`, `enqueued`, `skipped`, `failed`) are logged with sanitized dynamic values, and the pipeline step completes normally.

**Acceptance Scenarios**:

1. **Given** a freshly generated publication Knowledge Base with multiple biological objects where publishing one object fails, **When** the publishing process runs, **Then** the failure is recorded in the `failed` count, the remaining valid objects in the list continue to be published normally, and a summary reporting `received`, `enqueued`, `skipped`, and `failed` counts is logged.
2. **Given** the message broker is unreachable during Knowledge Base generation for a pipeline, **When** publishing biological objects fails, **Then** the error is caught and logged without failing the publication, aborting remaining publications, or marking the Knowledge Base generation pipeline step as failed.
3. **Given** a publication identifier, biological object name, or broker error message containing line-break control characters during a publish failure, **When** the system writes log entries, **Then** all dynamic values are sanitized before logging to prevent log injection.

---

### User Story 4 - Remove Obsolete Synchronous Catalog Write Path While Preserving Catalog Reads (Priority: P2)

As a platform maintainer, I want the obsolete synchronous biological object submission path to the central catalog removed while keeping all existing catalog read queries intact, so that the service maintains a single clean publishing mechanism without breaking existing biological object lookups.

**Why this priority**: Leaving the legacy synchronous write path in place creates dead code and maintenance burden, whereas preserving existing read queries ensures all other pipeline steps that query the catalog continue working without regression.

**Independent Test**: Can be fully tested by verifying that no synchronous write dispatch to the central biological objects catalog occurs or exists in the service, while all existing biological object lookup queries continue to function normally.

**Acceptance Scenarios**:

1. **Given** a Knowledge Base generation run with freshly extracted biological objects, **When** objects are dispatched, **Then** zero synchronous write requests are sent to the central biological objects catalog.
2. **Given** existing pipeline workflows that query biological objects (such as querying by pipeline and hierarchy level or querying parent, sibling, and child relationships), **When** those workflows execute, **Then** all existing catalog read queries continue to operate without regression.

---

### Edge Cases

- What happens when a freshly extracted publication Knowledge Base has a null or empty list of biological objects? The publishing operation immediately returns zero enqueued objects without contacting the message broker.
- What happens when a publication's biological object list is non-empty, but every entry is null or normalizes to a blank name? Every entry is counted as skipped, zero messages are published, and the summary log reflects zero enqueued and zero failed items.
- What happens when a biological object has no biotypes? The published message includes an empty list (`[]`) for `biotypes` rather than null.
- What happens when a biological object has duplicate synonyms or duplicate biotypes with differing casing or whitespace? Biotypes are trimmed, uppercased, and deduplicated; synonyms are trimmed and deduplicated.
- What happens when a publication is processed on a cache hit (the publication already has a cached Knowledge Base)? The system does not publish any biological objects to the message queue for that publication, preventing duplicate queue traffic.
- What happens when automated tests run in an environment without a live message broker? Test execution remains isolated and passes without requiring an active external broker connection.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: During Knowledge Base generation, for every publication whose Knowledge Base is freshly generated (cache miss), the system MUST publish each valid extracted biological object directly to the dedicated biological objects asynchronous message queue.
- **FR-002**: During Knowledge Base generation, for any publication whose Knowledge Base was previously cached (cache hit), the system MUST NOT re-publish its biological objects to the message queue.
- **FR-003**: The system MUST publish biological objects at a granularity of one message per normalized biological object, matching the downstream consumer's message contract (`name`, `biotypes`, and `synonyms`).
- **FR-004**: Before publishing, the system MUST normalize every biological object entry, discarding null entries and entries whose normalized `name` is null or blank.
- **FR-005**: For biological objects with a `@PREFIX_SUFFIX` name format, the system MUST publish the clean suffix as `name`, merge the uppercased prefix with the item's trimmed, uppercased, deduplicated `biotypes`, and set `synonyms` to a single-element list containing the clean name.
- **FR-006**: For biological objects with a plain name (without `@PREFIX_`), the system MUST publish the trimmed `name`, non-null trimmed and deduplicated `synonyms` (defaulting to a single-element list containing the trimmed `name` when empty), and non-null trimmed, uppercased, deduplicated `biotypes` (`[]` if none).
- **FR-007**: When processing a list of biological objects for publishing, the system MUST guard against null or empty lists by returning zero published messages without invoking the message broker.
- **FR-008**: The system MUST enforce per-item fault isolation when publishing a list of biological objects so that a failure on one item is caught and counted without aborting the remaining items in the list.
- **FR-009**: After processing a publication's biological object list, the system MUST record a sanitized summary log containing the counts of `received`, `enqueued`, `skipped`, and `failed` items.
- **FR-010**: The system MUST enforce pipeline-level non-blocking fault isolation so that any message broker outage or publishing failure is caught and logged without failing the publication or aborting Knowledge Base generation for the pipeline.
- **FR-011**: The system MUST sanitize all dynamic or untrusted values (including biological object names, publication identifiers, and error messages) before writing them to logs to prevent log injection.
- **FR-012**: The system MUST remove the obsolete synchronous biological objects write/upsert dispatch path to the central biological objects catalog while keeping all existing catalog read/query operations intact.

### Key Entities

- **Knowledge Base Biological Object**: A raw biological entity extracted during Knowledge Base generation for a publication, consisting of a raw name (plain or `@PREFIX_SUFFIX`), optional biotypes, and optional synonyms.
- **Published Biological Object Message**: A standardized, self-contained asynchronous message representing a single normalized biological entity delivered to the central catalog's ingestion queue, containing a required non-blank `name`, a non-null list of uppercased deduplicated `biotypes`, and a non-null list of trimmed deduplicated `synonyms`.
- **Publish Batch Summary**: The per-publication operational accounting of a publishing run, tracking `received`, `enqueued`, `skipped`, and `failed` item counts.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of valid biological objects from freshly generated (cache-miss) publication Knowledge Bases are published as individual normalized messages directly to the biological objects message queue.
- **SC-002**: 0 biological object messages are published for publications served from a previously cached Knowledge Base (cache hit) or for publications with zero valid biological objects.
- **SC-003**: 0 synchronous write requests to the central biological objects catalog remain in the service, while 100% of existing catalog read queries continue to succeed without regression.
- **SC-004**: 100% of valid remaining biological objects in a publication are still published when an individual item fails to publish, and 100% of Knowledge Base generation runs complete without failing when the message broker is unavailable.
- **SC-005**: 100% of log statements emitted during publishing and failure handling sanitize dynamic identifiers, object names, and error messages against line-break/control-character injection.

## Assumptions

- The shared message broker is already provisioned and accessible to both this service (as producer) and the central biological objects catalog service (as consumer), and both services adhere to the synchronized durable exchange, routing key, queue binding, and message payload contract.
- The central biological objects catalog consumer processes one normalized biological object message per delivery and handles downstream deduplication, enrichment, and ontology indexing asynchronously.
- During rollout, this service is deployed before the central biological objects catalog removes its legacy synchronous biological object submission endpoint, ensuring uninterrupted message flow.
- Existing message broker connection credentials and host configuration already used by other messaging channels in this service will be reused for the new outgoing channel.
