# Proposal

## Why

The cumulus-loader will remove COP objects whose Cumulus record is gone (roadmap phase 3). Its preview compares the object ids COP holds for one Cumulus category with the record ids Cumulus still has, and nothing in cop3-backend lists an edition's object ids today. The loader reaches COP only through cop3-backend, the single reader and writer of the COP database, so the list comes from here. Phase 2 (reindex) needs the same list.

## What Changes

- New endpoint `GET /admin/editions/{medium}/{collection}/{year}/{month}/{edition}/object-ids`: the edition's object ids, each once, one per line, sorted in the database's order, as `text/plain; charset=UTF-8`. Plain text is the least code here; the loader sends `Accept: text/plain`.
- Optional `?category=<N>`: only objects linked to the category `<edition>/subject<N>/da/`. An object is linked to its own category and every category above it (the MODS category path lists the whole chain), so this also covers all subcategories of `N`.
- 404 with a fixed text for an edition that does not exist; 400 for a `category` that is not a whole number; 500 with a fixed text when the database fails.
- `changelog.txt` entry, with the same `/admin/*` deployment condition as `DELETE /admin/objects`.

Non-breaking for existing clients (luftfoto, Annotator, the old cumulus-data-jobs): a new read-only path under `/admin/editions`; `GET /admin/editions` and every other path, payload and status code stay as they are, and the database schema does not change.

Out of scope:
- Authentication for `/admin/*` (later, separate change; the proxy restriction applies meanwhile).
- Paging: one edition's ids fit in one answer (about 50 bytes per id, so about 1 MB for 20,000 objects).
- Indexing, counts and other object data (phase 2 adds what reindex needs).
- Objects in Solr but not in the database.

## Capabilities

### New Capabilities

### Modified Capabilities
- `admin-editions-api`: adds listing an edition's object ids, optionally for one category.

## Impact

- `AdminEditionService`, the new `ObjectIdStore` and `HibernateObjectIdStore`, their tests, `changelog.txt`.
- Read-only queries on `OBJECT` and `CATEGORY_JOIN`; no new dependencies.
- Targets `feature/cumulus-loader`. The cumulus-loader change `del-record-deletion` depends on it.
