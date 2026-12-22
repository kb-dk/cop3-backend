# Design

## Context

- Objects live in the `OBJECT` table (Hibernate entity `Object`, `Object.hbm.xml`, Hibernate 5.4.24). An object id is the full path, e.g. `/images/luftfo/2011/maj/luftfoto/object12345`; `CreateService` builds it from the same six path segments this endpoint uses.
- Rows that point at an object, from the mappings: `CATEGORY_JOIN.OID` (set `categories`, not inverse), `TAG_JOIN.OID` (set `keywords`, entity `TagJoin`), `COMMENTS.XLINK_TO` (set `comments`, entity `Comment`), and `AUDIT_TRAIL.OID` (no mapping to `Object`). The database's foreign keys are not visible in the repository's mappings; task 1.1 lists them.
- `CopSolrClient.deleteCobjectFromSolr(id)` deletes by id and commits. Connection errors arrive wrapped in a `RuntimeException`; HTTP errors from Solr arrive as an unwrapped `SolrException`. Deleting an id Solr does not have succeeds (demo step 5.1.2: the repeat answered 204).
- `Object.deleted` is a primitive `char` while the `DELETED` column may be NULL (`Object.hbm.xml:23-25`), so loading a full entity can fail on old rows; `AdminEditionService` hit the same trap with `visiblePublic`.
- `HibernateMetadataWriter.createAuditTrail` writes one `AUDIT_TRAIL` row per update with id `<oid>-<objVersion>`; nothing reads audit ids.
- `dk.kb.cop3.backend.scripts.DeleteObjects` deletes from Solr first, then the row, with no check for user content.
- The `DELETED` column exists but nothing reads it; it is out of scope.
- `AdminEditionService` (change `g-admin-editions-list`) sets the style: one session per request, closed in `finally`, rollback when active, fixed plain-text error bodies, Gson-free here because there is no body.
- Tests: JUnit 5 only (no Mockito, no test database). `AdminEditionQueryTest` builds a `SessionFactory` offline from the `*.hbm.xml` files to compile HQL.

## Goals / Non-Goals

**Goals:**
- One call deletes one object from the database and Solr, or changes nothing.
- A repeat after any failure finishes the job.

**Non-Goals:**
- Guarding against writers that add user content without a foreign key to `OBJECT`: the row lock (decision 2) makes inserts into `TAG_JOIN` and `COMMENTS` wait only because their foreign keys take a key-share lock on the `OBJECT` row (task 1.1 found both locally; production is checked before first use).
- A delete history beyond the existing audit trail and the log line.

## Decisions

1. **One resource class, `AdminObjectService`, at `@Path("/admin/objects")`,** with one `@DELETE` method on `{medium}/{collection}/{year}/{month}/{edition}/{id: object[0-9]+}`. The pattern keeps category documents (`<edition>/subject<N>`, `opml2solr.xsl`) out of reach, because an unknown id still deletes in Solr (decision 3); `SolrizrService` also restricts its id with a regex, though it allows subjects too. Any other last segment gets Jersey's 404. The id is built exactly as `CreateService` builds it, but all six segments are `String` (`CreateService` GET declares `int year`, which would turn `02011` into `2011` and give 404 for a non-numeric year). *Alternative:* one `{id: .+}` segment; rejected, because the six-segment shape matches the existing write endpoints and the loader already has those segments.

2. **Order inside one transaction: read, check, audit, delete, flush, Solr, commit.**
   - Read the last state with a projection (`select o.id, o.edition.id, o.mods, o.objVersion, o.point from Object o where o.id = :id`) under a pessimistic write lock (`for update`), never the full entity (see Context). No row → not found (decision 3). The lock makes a tag or comment added by another writer wait until this delete ends, instead of being deleted with the object in the window between the counts and the delete.
   - Count comments (`select count(c) from Comment c where c.xlink_to = :id`) and tags (`select count(t) from TagJoin t where t.object.id = :id`); either above 0 → rollback, 409.
   - Save one `AuditTrail` row (decision 7).
   - Bulk HQL `delete from Object o where o.id = :id`, then `flush`. Hibernate 5.4.24 first deletes the object's rows in every many-to-many table (`CATEGORY_JOIN`, `TAG_JOIN`), then the `OBJECT` row (`DeleteExecutor`, lines 106–151 and 171–177).
   - `deleteCobjectFromSolr(id)` in its own `try`/`catch (RuntimeException)`, also when the object was absent (decision 3). Solr fails → rollback → 502; the database is unchanged.
   - Commit fails → 500; Solr has lost the document but the row stays.
   - **Why this order:** after a 502 or 500 the row is still in the database, so the loader's next preview lists the object again and a repeat finishes the delete. Committing the database before Solr would leave an orphan search document that no preview finds. A 502 can still leave the Solr delete pending in Solr's update log, visible at the next commit; the loader must repeat or report every 502.
   *Alternative:* Solr first, as the old script does. Rejected: a database error would then leave the object in the database but missing from search. *Alternative:* `session.get` plus `session.delete`. Rejected: the full load fails on a NULL `DELETED` and on other old NULLs in mapped not-null columns.

3. **An unknown id answers 204 and still deletes in Solr.** This makes a repeat after a failed commit, or after an earlier crash, clean up the Solr side. Deleting an id Solr does not have is harmless.

4. **Fixed plain-text bodies** (`object has comments`, `object has tags`, `search index unavailable`, `delete failed`), as in `AdminEditionService`. 409 bodies name the reason so the loader can show it per object.

5. **Logging:** one INFO line per delete with the id (every Unicode control character, C0 and C1 including NEL, and U+2028 and U+2029 replaced, as the five other segments are free text) and the outcome (`deleted`, `not found`, `has comments`, `has tags`); ERROR with the exception for 500 and 502. Object ids are paths without personal data.

6. **Tests without a database:**
   - The flow is a package-private static `delete(String id, ObjectStore db, Consumer<String> solrDelete)`. `ObjectStore` is a package-private top-level interface (`lastState`, `countComments`, `countTags`, `saveAudit`, `deleteAndFlush`, `commit`, `rollback`) with one Hibernate implementation. A hand-written fake proves the call order, 409, 502 with rollback, 500 on a failed commit, and the Solr delete for an unknown id, in plain JUnit.
   - The offline `SessionFactory` test compiles the projection, the two counts and the bulk delete (package-private constants), and checks that the tag count's SQL filters on `oid` without a join to `OBJECT`.
   - The real behaviour (rows, Solr, 502) is proven in the demo against the legacy stack, the same way G was.
   *Alternative:* a Testcontainers Postgres test; rejected for now, because it is a new dependency and the schema DDL is not in the repository.

7. **The audit row** (user decision 2026-12-22) follows `createAuditTrail`, with the last MODS so the deleted version is kept:
   - id `<oid>-deleted-<epoch ms>`: unique, and cannot collide with the `<oid>-<objVersion>` ids of updates, also if the object is published again later;
   - `OID`, `EID` (edition id), `MODS`, `POINT` and `OBJ_VERSION` from the projection (`OBJ_VERSION` 0 when NULL, the column is not-null);
   - `DELETED` = `'Y'`; `LAST_MODIFIED` = the delete time in epoch ms, as the writer stores it; `LAST_MODIFIED_BY` = `admin-delete`.
   *Alternative:* id `<oid>-<objVersion>`, as updates use. Rejected: a republished object restarts its version and would collide.

## Risks / Trade-offs

- [A foreign key to `OBJECT` that the mappings do not show, e.g. from `AUDIT_TRAIL`] → every delete answers 500. Task 1.1 lists the foreign keys before implementation; if one blocks, the design changes before code is written.
- [`XLINK` rows may name the object] → not checked (user decision); nothing in cop3-backend reads XLINK, so rows naming a deleted object are left as they are.
- [`COMMENTS.XLINK_TO` might hold a URI instead of the bare id for some rows] → the comment check would miss them. Code writes the bare id (luftfoto → Annotator); task 1.1 counts rows that do not start with `/`.
- [A foreign key from `AUDIT_TRAIL` with `ON DELETE CASCADE`, or a trigger on `OBJECT`] → would remove or alter history. Task 1.1 lists both.
- [No authentication] → anyone who can reach cop3-backend can delete objects. Deployment condition in the proposal and the changelog.
- [Solr commit per call] → slow for thousands of deletes. The loader's limit (500 objects per apply) keeps one apply to minutes; a batch endpoint can come later.

## Migration Plan

Deploy the new WAR. Rollback: deploy the previous WAR; nothing in the database changes.
