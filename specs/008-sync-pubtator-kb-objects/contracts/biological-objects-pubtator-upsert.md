# Contract: PubTator Biological Objects Batch Upsert (`search-biological-objects`)

**Feature**: `008-sync-pubtator-kb-objects`  
**Direction**: Outbound HTTP call from `pubmed-integration` to `search-biological-objects`  
**Client Config Key**: `biological-objects-api` (`biological-objects-api/mp-rest/url`)

## 1. HTTP Endpoint

- **Method**: `POST`
- **Path**: `/biological-object/pubtator` (relative path in `BiologicalObjectsHttpClient`: `biological-object/pubtator`)
- **Content-Type**: `application/json`

## 2. Request Payload

JSON array of normalized biological objects (`List<PubtatorBiologicalObjectRequest>`). Must never be sent when empty (guarded before HTTP invocation).

```json
[
  {
    "name": "IFNG",
    "biotypes": ["PROTEIN"],
    "synonyms": ["IFNG", "IFN-GAMMA"]
  },
  {
    "name": "ATP",
    "biotypes": ["CHEMICAL"],
    "synonyms": ["ATP"]
  }
]
```

### Field Specification

| Field | Type | Required | Constraints |
| --- | --- | --- | --- |
| `name` | `string` | Yes | Non-blank trimmed biological object name (suffix only when source had `@PREFIX_SUFFIX`). |
| `biotypes` | `string[]` | Yes | Deduplicated, trimmed, uppercased biotypes (may be `[]`). |
| `synonyms` | `string[]` | Yes | Non-empty list of trimmed, non-blank synonyms (at minimum `[name]`). |

## 3. Response Contract

- **Success**: `202 Accepted`
  ```json
  {
    "message": "PubTator biological objects processing started",
    "totalObjects": 2
  }
  ```
  `BiologicalObjectsHttpClient` declares a `void` return type, consuming and closing the HTTP response cleanly without leaking JAX-RS `Response` resources.

- **Failure / Timeout**: Any 4xx/5xx HTTP status or transport/timeout exception thrown by the client is caught in `GenerateKbForPipelineUseCase#dispatchPubtatorBiologicalObjects`, logged with `LogSanitizer.sanitize(pmid)` and `LogSanitizer.sanitize(e.getMessage())`, and does not abort `processPmid` or `BUILD_KNOWLEDGE_BASE`.

## 4. Internal Java Port & Service Contracts

- **Domain Outbound Port** (`com.biopatternsg.domain.ports.out.external_repositories.BiologicalObjectsRepository`):
  - `void upsertPubtatorObjects(List<PubtatorResult.KbObjectItem> objects);`
- **Application Service** (`com.biopatternsg.application.services.BiologicalObjectsService`):
  - `void upsertPubtatorObjects(List<PubtatorResult.KbObjectItem> objects);`
- **Infrastructure Internal Service** (`com.biopatternsg.infrastructure.internal_services.QueryBiologicalObjects`):
  - `void upsertPubtatorObjects(List<PubtatorResult.KbObjectItem> objects);`
- **MicroProfile REST Client** (`com.biopatternsg.infrastructure.clients.internal.BiologicalObjectsHttpClient`):
  - `void upsertPubtatorObjects(List<PubtatorBiologicalObjectRequest> requests);`
