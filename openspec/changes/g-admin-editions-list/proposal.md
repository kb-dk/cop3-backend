# Proposal

## Why

The new loader (`cumulus-loader`) replaces `cumulus-data-jobs`. Publishing an edition needs to know the edition's Cumulus catalog, top category and normalisation rule. The old module reads these with raw SQL on COP's `edition` table (`ConfigurationUpdate.java`). The new loader may write and read COP only through cop3-backend, and no endpoint returns these fields today: `GET /editions/` returns RSS for the public site, without the Cumulus fields.

## What Changes

- New endpoint `GET /admin/editions`. It returns a JSON array with one entry per edition in COP's `edition` table: `id`, `name`, `cumulusCatalog`, `cumulusTopCategory`, `normalisationRule`. Entries are sorted by `id`.
- Read-only: no writes to the database or Solr.
- No authentication, like the rest of cop3-backend today. The fields carry no personal data or secrets.
- The list includes editions hidden from the public (`VISIBLE_TO_PUBLIC` not `1`), because the loader must publish into an edition before it goes public; the old loader read all editions too. Their ids and names become readable without login, so a network or proxy restriction on `/admin/*` is required before any deployment beyond a developer machine (user decision, 2026-12-17).

**Non-breaking for existing clients:** the change only adds a new path under `/admin/`, where nothing exists today. Existing endpoints, payloads, status codes and auth stay as they are. The database schema is unchanged. Gson is already a dependency, so nothing new is added. luftfoto, Annotator and `cumulus-data-jobs` do not call `/admin/*`.

**Out of scope:**
- Creating, editing or deleting editions (a later change, `add-admin-edition-write`).
- Other edition fields (UI texts, OPML, status, log).
- Authentication for `/admin/*` (a later, separate change).
- The loader's use of the list (a separate loader change, roadmap block G2).

## Capabilities

### New Capabilities
- `admin-editions-api`: read access for the loader to COP's edition configuration under `/admin/editions`.

### Modified Capabilities
None.

## Impact

- New Jersey resource in `dk.kb.cop3.backend.crud.api` (picked up by the existing package scan in `web.xml`).
- One new unit test. The existing tests need a live database and server; they are not touched.
- Consumers: `cumulus-loader` only.
