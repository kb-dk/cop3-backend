# Tasks

## 1. Check the data

- [x] 1.1 The user checked category link coverage on the local legacy database (counts only). Result: `kortatlas` 120 objects / 120 linked to the top category, `daellsvarehus` 27 / 27, `billeder` 24 / 23, the other 13 editions 0. The `<edition>/subject<N>/da/` format holds; the one unlinked object can never become a candidate (safe direction). Production sizes are unknown (luftfoto is empty locally).

## 2. Endpoint

- [x] 2.1 Add the `object-ids` GET to `AdminEditionService` with decisions 1–5, and Javadoc. Check: `mvn -B -o -DskipTests package` builds the WAR (JDK 11 container). Result: done in `AdminEditionService` with `ObjectIdStore`/`HibernateObjectIdStore`; the WAR builds.

## 3. Tests

- [x] 3.1 Compile the three queries offline and check their SQL filters (`EID=?`, the `CATEGORY_JOIN` join, `CID=?` and `distinct`); unit-test the answer method with a fake store: ids, empty edition, unknown edition 404, `category=abc` 400, store failure 500. Check: `mvn -B -o -Dtest='Admin*Test' test` passes. Result: 38 `Admin*` tests pass (11 new); the category SQL filters on the joined `CATEGORY.ID`, joined on `CATEGORY_JOIN.CID`, not on `CID=?` directly.
- [x] 3.2 Revert evidence: drop the category condition from the category query, and drop the edition-existence 404; each fails a test. Restore from copies and confirm with `cmp`. Check: logs in `/home/dgj/cumulus-loader-evidence/<run>/`. Result: no category condition failed 1 test, no edition-existence 404 failed 5; both files restored, `cmp` identical; logs in `run183/3.2-mutant-{a,b}.log`.

## 4. Docs

- [x] 4.1 `changelog.txt` entry under the unreleased version, with the `/admin/*` deployment condition. Check: `grep -n "object-ids" changelog.txt`. Result: line added under `v.3.0.15`.

## 5. Demo (legacy stack)

- [x] 5.1 Deploy the WAR; for one edition, counts only: with `-H 'Accept: text/plain'`, the number of lines from `object-ids` equals `select count(*) from object where eid = '<edition>'`; with `?category=<top category>` it equals the count of `category_join` rows for `<edition>/subject<top>/da/`; an unknown edition gives 404; `?category=abc` gives 400; `GET /admin/editions` answers as before. Check: each step behaves as written; record the result here. Result (2026-12-22, `kortatlas`): edition 120 lines, all distinct and `object<digits>`-shaped = 120 objects in the database; `?category=206` (top) 120 = 120 linked rows; unknown category 200 empty; `abc` 400; unknown edition 404; `Accept: application/json` 406, no `Accept` 200; content type `text/plain;charset=UTF-8`; `GET /admin/editions` 200 with 16 editions; syndication 200; no ERROR in the log.

## Workflow follow-up

- The PR targets `feature/cumulus-loader`.
- After merge: archive this change, then `openspec validate --specs --strict`.

## 6. Review fixes (runs 184–187)

- [x] 6.1 Test that runs `HibernateObjectIdStore.editionExists` against a JDBC stand-in (counts 0 and 1, bound edition id). Result: 39 `Admin*` tests pass; the mutant `> 0` → `>= 0` fails it (`run188/m6.log`), restored and confirmed with `cmp`.
- [x] 6.2 Text: 400 rule says "in the 32-bit integer range"; requirement renamed "Errors of the object list"; changelog repeats the proxy path-rule caveat; proposal says 50 bytes per id and names the store classes. Check: `openspec validate d2-admin-object-ids --strict`.
