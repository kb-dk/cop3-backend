# Tasks

## 1. Check the data

- [x] 1.1 The user checked category link coverage on the local legacy database (counts only). Result: `kortatlas` 120 objects / 120 linked to the top category, `daellsvarehus` 27 / 27, `billeder` 24 / 23, the other 13 editions 0. The `<edition>/subject<N>/da/` format holds; the one unlinked object can never become a candidate (safe direction). Production sizes are unknown (luftfoto is empty locally).

## 2. Endpoint

- [ ] 2.1 Add the `object-ids` GET to `AdminEditionService` with decisions 1–5, and Javadoc. Check: `mvn -B -o -DskipTests package` builds the WAR (JDK 11 container).

## 3. Tests

- [ ] 3.1 Compile the three queries offline and check their SQL filters (`EID=?`, the `CATEGORY_JOIN` join, `CID=?` and `distinct`); unit-test the answer method with a fake store: ids, empty edition, unknown edition 404, `category=abc` 400, store failure 500. Check: `mvn -B -o -Dtest='Admin*Test' test` passes.
- [ ] 3.2 Revert evidence: drop the category condition from the category query, and drop the edition-existence 404; each fails a test. Restore from copies and confirm with `cmp`. Check: logs in `/home/dgj/cumulus-loader-evidence/<run>/`.

## 4. Docs

- [ ] 4.1 `changelog.txt` entry under the unreleased version, with the `/admin/*` deployment condition. Check: `grep -n "object-ids" changelog.txt`.

## 5. Demo (legacy stack)

- [ ] 5.1 Deploy the WAR; for one edition, counts only: with `-H 'Accept: text/plain'`, the number of lines from `object-ids` equals `select count(*) from object where eid = '<edition>'`; with `?category=<top category>` it equals the count of `category_join` rows for `<edition>/subject<top>/da/`; an unknown edition gives 404; `?category=abc` gives 400; `GET /admin/editions` answers as before. Check: each step behaves as written; record the result here.

## Workflow follow-up

- The PR targets `feature/cumulus-loader`.
- After merge: archive this change, then `openspec validate --specs --strict`.
