# Proposal

## Why

Records deleted in Cumulus are never removed from COP: the old loader cannot delete, and the only tool is the command-line script `dk.kb.cop3.backend.scripts.DeleteObjects`, which needs a config file on the server and ignores user content. The new loader (cumulus-loader, phase 3) will find COP objects whose Cumulus record is gone and delete them after an operator confirms. It needs one endpoint in cop3-backend, the single writer of the COP database and Solr, that deletes one object safely and can be retried.

## What Changes

- New endpoint `DELETE /admin/objects/{medium}/{collection}/{year}/{month}/{edition}/{id}`, using the same path shape and object id as `PUT`/`POST /create/...`.
- **204** when the object is deleted, and also when it does not exist (a repeated delete is harmless and also removes a Solr document left behind by an earlier, half-finished delete).
- **409** with a fixed text when the object has comments or tags in the COP database (user decision 2026-12-22): user content is never deleted.
- **502** with a fixed text when Solr does not confirm the delete; the database is left unchanged, so the call can be repeated.
- The object's category links are removed with it; its audit trail rows stay as history, and the delete adds one audit row with the object's last state, marked deleted (user decision 2026-12-22).
- `changelog.txt` entry, with the note that `/admin/*` has no authentication yet.

Non-breaking for existing clients (luftfoto, Annotator, the old cumulus-data-jobs): it adds a new path under `/admin/*` and a new HTTP method there; no existing path, payload, status code or the database schema changes. `DeleteObjects` is left as it is.

**Deployment condition (user decision 2026-12-22):** until cop3-backend has authentication, a deployment beyond a developer machine must restrict `/admin/*` to the loader at the proxy or network level. The changelog entry says so.

Out of scope:
- Authentication for `/admin/*` (later, separate change).
- Deleting several objects, a category or an edition in one call; the loader calls once per object.
- Checking Annotator's own database; its data for a deleted object may be left orphaned (roadmap open question, before cut-over).
- The `DELETED` flag on objects (soft delete); it is not used today and stays unused.
- `XLINK` rows that name the object: nothing in cop3-backend reads them, so they are left as they are and do not block (user decision 2026-12-22).
- Everything on the loader side: the preview, limits, confirm and apply (a later change in cumulus-loader).

## Capabilities

### New Capabilities
- `admin-object-deletion`: deleting one COP object from the database and Solr on request from the loader, refusing objects with user content, and safe to repeat.

### Modified Capabilities

## Impact

- New resource class in `dk.kb.cop3.backend.crud.api` (next to `AdminEditionService`) and its unit tests.
- Uses the existing Hibernate mappings and `CopSolrClient`; no new dependencies, no schema change.
- `changelog.txt`.
- Targets the integration branch `feature/cumulus-loader`, which already holds `g-admin-editions-list`; `master` gets the loader-facing work in one merge at cut-over.
