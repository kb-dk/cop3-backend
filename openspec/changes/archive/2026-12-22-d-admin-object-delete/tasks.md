# Tasks

## 1. Check the database

- [x] 1.1 The user lists the foreign keys that point at `OBJECT` in the local legacy COP database, printing constraint definitions only, no rows: `docker exec <postgres container> psql -U <user> -d <db> -c "select conrelid::regclass, conname, pg_get_constraintdef(oid) from pg_constraint where confrelid = 'object'::regclass"`. Also list triggers on `OBJECT` (`select tgname, pg_get_triggerdef(oid) from pg_trigger where tgrelid = 'object'::regclass and not tgisinternal`), and, counts only, comments whose `xlink_to` does not start with `/` (`select count(*) filter (where xlink_to like '/%'), count(*) filter (where xlink_to not like '/%') from comments`). Check: the output is recorded here. Design decision 2 is revised before task 2.1 if a table other than `CATEGORY_JOIN`, `TAG_JOIN` or `COMMENTS` holds a foreign key, any key is `ON DELETE CASCADE` or `DEFERRABLE`, a trigger exists, or the second comment count is above 0.

  - Result (user, 2026-12-22, local legacy database): foreign keys to `object` only from `tag_join(oid)`, `category_join(oid)` and `comments(xlink_to)`, none `ON DELETE CASCADE` or `DEFERRABLE`; no triggers; comments: 0 with a bare id, 0 other (the local copy has no comments). Design unchanged.

## 2. Endpoint

- [x] 2.1 Add `AdminObjectService` in `dk.kb.cop3.backend.crud.api`: `DELETE /admin/objects/{medium}/{collection}/{year}/{month}/{edition}/{id}` with the `ObjectStore` seam, order, audit row, answers and log lines of design decisions 2–7, and Javadoc on the class and the non-private members. Check: `mvn -B -DskipTests package` builds `target/cop3-backend.war` (JDK 11 Maven container).

## 3. Tests

- [x] 3.1 With a hand-written `ObjectStore` fake, unit-test `delete(...)`: deleted (audit saved before the delete, Solr after flush, commit last), not found (Solr still called, no audit), comment and tag (409, no delete, no Solr), Solr throws (rollback, no commit, 502), commit throws (500); each fixed body. In the offline `SessionFactory` test, compile the four HQL constants and check the tag count's SQL filters on `oid` without a join. Check: `mvn -B -Dtest='Admin*Test' test` passes.
- [x] 3.2 Revert evidence: move the Solr call after the commit and a flow test fails; drop the Solr call for an unknown id and a flow test fails; change the tag query's property path and the query test fails. Restore from copies and confirm with `cmp`. Check: logs in `/home/dgj/cumulus-loader-evidence/<run>/`.

  - Result (`run173`, 2026-12-22): Solr after commit fails 4 flow tests (`m1-solr-after-commit.log`); no Solr call for an unknown id fails 1 (`m2-no-solr-for-unknown.log`); tag query on `t.tag.id` fails 1 query test (`m3-tag-property-path.log`). All three mutations restored from copies, `cmp` identical; 22/22 pass afterwards (`final-test.log`).

## 4. Docs

- [x] 4.1 Add the endpoint to `changelog.txt` in its existing format, with the deployment condition (restrict `/admin/*` to the loader until auth exists). Check: `grep -n "admin/objects" changelog.txt` shows the entry.

## 5. Demo (user, legacy stack)

- [x] 5.1 Deploy the WAR to the legacy stack. Pick a test object with no comments or tags, and note the Solr count for its edition (counts only).
  1. `curl -X DELETE` its admin URL, timing the call: 204; its syndication URL now answers an empty feed, the edition's Solr count is one lower, and, counts only, `select count(*) from category_join where oid = '<id>'` gives 0 and `select count(*) from audit_trail where oid = '<id>' and deleted = 'Y'` gives 1.
  2. Repeat the call: 204, and the audit count with `deleted = 'Y'` is still 1.
  3. An object with a comment or tag, if the local database has one: 409 with the reason, and the object is still there.
  4. Stop the Solr container, delete another object: 502, and the object is still in the database. Start Solr, repeat: 204.
  5. `GET /admin/editions` and `/editions/` answer as before.
  6. Restore the deleted objects by publishing their category again with the loader.

  Check: each step behaves as written; record the result here.
  - Result (user, 2026-12-22, legacy stack, WAR from `1bdfb48`):
    1. Object with 14 category links, no tags or comments, 3 audit rows: 204 in 0.21 s; Solr 0, object 0, category links 0, audit rows 4 with one `deleted = 'Y'`. Its syndication URL gives an empty RSS feed (200, no items), as for any unknown id, as for any unknown id (task text corrected from 404).
    2. Repeat: 204 in 0.03 s, nothing changed.
    3. Not run: the local database has no comments and no tags (0 objects in `tag_join`). The 409 is proven only by the unit tests.
    4. Solr stopped: 502, object and its 8 category links unchanged, no audit row (rolled back); log `Could not delete … from Solr`. Solr started, repeat: 204, all gone, one audit row.
    5. `GET /admin/editions`, `/editions/` and a syndication URL: 200; `DELETE /admin/editions`: 405.
    6. Restoring left to the user; the local copy keeps the two objects deleted until their categories are published again.

## 6. Review fixes (runs 174 and 176)

- [x] 6.1 Restrict `{id}` to `object[0-9]+` (design decision 1). Check: a JAX-RS-level or reflection test shows the template; on the demo stack `DELETE …/subject203` answers 404 and its Solr document stays.
  - Demo-stack check (2026-12-22, after redeploying `210332c`): 20 deletes of `…/billeder/subject<N>` answered 404; the edition's Solr category count stayed 14,367; no delete reached the log.
  - Result (`f28a39e`, test in `707b9e1`): the test reads the `@Path` value by reflection and matches it with Jersey's `UriTemplate`. The demo-stack `subject203` check has not been run.
- [x] 6.2 Take a pessimistic write lock in the last-state read (design decision 2). Check: the offline query test shows `for update` in the generated SQL.
  - Proven with the PostgreSQL dialect used in tests; the production dialect is confirmed by the user before first use.
  - Result (`f28a39e`, test in `707b9e1`): `setLockOptions(PESSIMISTIC_WRITE)`; the generated SQL ends `where object0_.ID=? for update` with the test's `PostgisPG95Dialect` (`run177/lock-sql.log`). An alias lock (`setLockMode("o", ..)`) is silently ignored for this projection. The production dialect setting was not read.
- [x] 6.3 Replace CR and LF in the id before logging (design decision 5). Check: a unit test of the log-safe form; the revert check below.
  - Result (`f28a39e`, test in `707b9e1`): `AdminObjectService.logSafe`. The test covers the helper; no test reads the log output.
- [x] 6.4 Tests: the fake records the id with each call and the flow tests assert it; one test with a real `Point` in the last state, asserted on the audit row; the tag test uses 1 tag; the last-state query test pins its `where` clause; a fake rollback that throws, with Solr failing, still gives 502 `search index unavailable`. Check: `-Dtest='Admin*Test' test` passes.
  - Result (`707b9e1`): 26/26 `Admin*Test` tests pass (`run177/final-test.log`).
- [x] 6.5 Revert evidence for each of 6.1–6.4 (the test-critic's mutants M1–M5 now killed, and one for the lock and one for the log form). Check: logs in `/home/dgj/cumulus-loader-evidence/run177/`, each restored and `cmp` identical.
  - Result (`run177`, 2026-12-22): each mutant fails a test: `m1-null-point` 1, `m2-delete-by-edition-id` 4, `m3-more-than-one-tag` 1, `m4-filter-on-edition` 1, `m5-rollback-throws` 1, `m6-no-lock` 1, `m7-alias-lock` 1, `m8-no-crlf-replacement` 1, `m9-no-template-regex` 1 (logs `run177/<name>.log`). All restored from copies, `cmp` identical.
- [x] 6.6 `changelog.txt`: the deployment note also says the proxy rule must hold against `//admin`, `%61dmin` and `admin;x` forms, or use an allowlist. Check: `grep -n "allowlist" changelog.txt`.
  - Result (`f81e6e4`): done.

## 7. Second review fixes (runs 178–180)

- [x] 7.1 `logSafe` replaces every character below 0x20, 0x7F, U+0085, U+2028 and U+2029 (design decision 5). Check: a unit test with ESC, NEL and U+2028; a mutant back to CR/LF only fails it.
  - Result (`run181`): the CR/LF-only mutant fails the log-safe test (`run181/m1-crlf-only.log`); restored, `cmp` identical.
- [x] 7.2 A 409 test with a failing rollback still answers 409 with its fixed body. Check: the mutant `refuse` calling `db.rollback()` directly fails it.
  - Result (`run181`): a mutant `refuse` calling `db.rollback()` directly answers 500 and fails the new test (`run181/m2-refuse-direct-rollback.log`); restored, `cmp` identical.
- [x] 7.3 The lock test asserts the whole statement `lastState()` sends equals the SQL of `LAST_STATE_QUERY` plus ` for update`. Check: the mutant filtering on `o.edition.id` with the lock kept fails it.
  - Result (`run181`): the whole statement matched without normalising; a mutant filtering on `o.edition.id` fails it (`run181/m3-filter-on-edition.log`); restored, `cmp` identical.
- [x] 7.4 The template test refuses a bare `object`. Check: the mutant `object[0-9]*` fails it.
  - Result (`run181`): the mutant `object[0-9]*` fails the template test (`run181/m4-template-allows-bare-object.log`); restored, `cmp` identical.
- [x] 7.5 Javadoc on the four HQL constants; `ObjectStore`'s delete Javadoc names the category and tag links; the `//` comment between `@DELETE` and `@Path` moves above `@DELETE`. Check: `-Dtest='Admin*Test' test` passes.
  - Result (`run181`): 27/27 `Admin*Test` tests pass (`run181/final-test.log`); the WAR packages (`run181/package.log`).

## 8. Before first production use (user)

- Run the task 1.1 queries on the production database (counts and definitions only): foreign keys on `COMMENTS.XLINK_TO` and `TAG_JOIN.OID` to `OBJECT`, no cascade, no triggers.
- Confirm the production Hibernate dialect extends `PostgreSQL95Dialect`, so the lock renders as `for update`.
- Set up the proxy rule for `/admin/*` as `changelog.txt` says.

## Workflow follow-up

- The PR targets `feature/cumulus-loader`, not `master`.
- After merge: archive this change, then `openspec validate --specs --strict`.
