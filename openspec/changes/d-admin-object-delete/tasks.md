# Tasks

## 1. Check the database

- [ ] 1.1 The user lists the foreign keys that point at `OBJECT` in the local legacy COP database, printing constraint definitions only, no rows: `docker exec <postgres container> psql -U <user> -d <db> -c "select conrelid::regclass, conname, pg_get_constraintdef(oid) from pg_constraint where confrelid = 'object'::regclass"`. Check: the output is recorded here; if a table other than `CATEGORY_JOIN`, `TAG_JOIN` or `COMMENTS` holds one, design decision 2 is revised before task 2.1.

## 2. Endpoint

- [ ] 2.1 Add `AdminObjectService` in `dk.kb.cop3.backend.crud.api`: `DELETE /admin/objects/{medium}/{collection}/{year}/{month}/{edition}/{id}` with the order, answers and log lines of design decisions 2–5, and Javadoc on the class and the non-private members. Check: `mvn -B -DskipTests package` builds `target/cop3-backend.war` (JDK 11 Maven container).

## 3. Tests

- [ ] 3.1 Compile the two count queries in the offline `SessionFactory` test, and unit-test the outcome-to-response mapping (each status and fixed body). Check: `mvn -B -Dtest='Admin*Test' test` passes.
- [ ] 3.2 Revert evidence: change the tag query's property path and the query test fails; swap two bodies in the mapping and the mapping test fails. Restore from copies and confirm with `cmp`. Check: logs in the evidence folder.

## 4. Docs

- [ ] 4.1 Add the endpoint to `changelog.txt` in its existing format, with the deployment condition (restrict `/admin/*` to the loader until auth exists). Check: `grep -n "admin/objects" changelog.txt` shows the entry.

## 5. Demo (user, legacy stack)

- [ ] 5.1 Deploy the WAR to the legacy stack. Pick a test object with no comments or tags, and note the Solr count for its edition (counts only).
  1. `curl -X DELETE` its admin URL: 204; its syndication URL now answers 404, and the edition's Solr count is one lower.
  2. Repeat the call: 204.
  3. An object with a comment or tag, if the local database has one: 409 with the reason, and the object is still there.
  4. Stop the Solr container, delete another object: 502, and the object is still in the database. Start Solr, repeat: 204.
  5. `GET /admin/editions` and `/editions/` answer as before.
  6. Restore the deleted objects by publishing their category again with the loader.

  Check: each step behaves as written; record the result here.

## Workflow follow-up

- Merge `g-admin-editions-list` first; this branch is based on it.
- After merge: archive this change, then `openspec validate --specs --strict`.
