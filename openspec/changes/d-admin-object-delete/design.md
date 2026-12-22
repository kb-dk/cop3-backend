# Design

## Context

- Objects live in the `OBJECT` table (Hibernate entity `Object`, `Object.hbm.xml`, Hibernate 5.4.24). An object id is the full path, e.g. `/images/luftfo/2011/maj/luftfoto/object12345`; `CreateService` builds it from the same six path segments this endpoint uses.
- Rows that point at an object, from the mappings: `CATEGORY_JOIN.OID` (set `categories`, not inverse), `TAG_JOIN.OID` (set `keywords`, entity `TagJoin`), `COMMENTS.XLINK_TO` (set `comments`, entity `Comment`), and `AUDIT_TRAIL.OID` (no mapping to `Object`). The database's foreign keys are not visible in the repository's mappings; task 1.1 lists them.
- `CopSolrClient.deleteCobjectFromSolr(id)` deletes by id and commits, and wraps any Solr failure in a `RuntimeException`. Deleting an id Solr does not have succeeds.
- `scripts/DeleteObjects` deletes from Solr first, then the row, with no check for user content.
- The `DELETED` column exists but nothing reads it; it is out of scope.
- `AdminEditionService` (change `g-admin-editions-list`) sets the style: one session per request, closed in `finally`, rollback when active, fixed plain-text error bodies, Gson-free here because there is no body.
- Tests: JUnit 5 only (no Mockito, no test database). `AdminEditionQueryTest` builds a `SessionFactory` offline from the `*.hbm.xml` files to compile HQL.

## Goals / Non-Goals

**Goals:**
- One call deletes one object from the database and Solr, or changes nothing.
- A repeat after any failure finishes the job.

**Non-Goals:**
- Guarding against a comment or tag added between the check and the delete (one operator, a rare event; a foreign key, if present, turns it into a 500).
- A delete history beyond the existing audit trail and the log line.

## Decisions

1. **One resource class, `AdminObjectService`, at `@Path("/admin/objects")`,** with one `@DELETE` method on `{medium}/{collection}/{year}/{month}/{edition}/{id}`. The id is built exactly as `CreateService` builds it. *Alternative:* one `{id: .+}` segment; rejected, because the six-segment shape matches the existing write endpoints and the loader already has those segments.

2. **Order inside one transaction: check, delete the row, flush, delete in Solr, commit.**
   - Count comments (`select count(c) from Comment c where c.xlink_to = :id`) and tags (`select count(t) from TagJoin t where t.object.id = :id`); either above 0 → rollback, 409.
   - `session.get(Object.class, id)`; when present, `session.delete(object)` and `session.flush()`. Hibernate removes the rows of the non-inverse `categories` set before the entity row; the designer confirms this in the Hibernate 5.4 source.
   - `deleteCobjectFromSolr(id)`, also when the object was absent (decision 3).
   - Solr fails → rollback → 502; the database is unchanged.
   - Commit fails → 500; Solr has lost the document but the row stays, and a repeat finishes the delete.
   *Alternative:* Solr first, then the database, as the old script does. Rejected: a foreign key or other database error would then leave the object in the database but missing from search. With flush first, a database error stops the call before Solr is touched.

3. **An unknown id answers 204 and still deletes in Solr.** This makes a repeat after a failed commit, or after an earlier crash, clean up the Solr side. Deleting an id Solr does not have is harmless.

4. **Fixed plain-text bodies** (`object has comments`, `object has tags`, `search index unavailable`, `delete failed`), as in `AdminEditionService`. 409 bodies name the reason so the loader can show it per object.

5. **Logging:** one INFO line per delete with the id and the outcome (`deleted`, `not found`, `has comments`, `has tags`); ERROR with the exception for 500 and 502. Object ids are paths without personal data.

6. **Tests without a database:**
   - Extend the offline `SessionFactory` test to compile the two count queries (as package-private constants).
   - The mapping from outcome to response (status and body) is a small package-private static method with a unit test.
   - The real behaviour (rows, Solr, 502) is proven in the demo against the legacy stack, the same way G was.
   *Alternative:* a Testcontainers Postgres test; rejected for now, because it is a new dependency and the schema DDL is not in the repository.

## Risks / Trade-offs

- [A foreign key to `OBJECT` that the mappings do not show, e.g. from `AUDIT_TRAIL`] → every delete answers 500. Task 1.1 lists the foreign keys before implementation; if one blocks, the design changes before code is written.
- [The `XLINK` table may hold relations to an object (`XLINK_FROM`/`XLINK_TO`)] → they are not checked and would be left pointing at nothing. Ask the user at approval whether they also block (409).
- [No authentication] → anyone who can reach cop3-backend can delete objects. Deployment condition in the proposal and the changelog.
- [Solr commit per call] → slow for thousands of deletes. The loader's limit (500 objects per apply) keeps one apply to minutes; a batch endpoint can come later.

## Migration Plan

Deploy the new WAR. Rollback: deploy the previous WAR; nothing in the database changes.
