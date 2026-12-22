# Tasks

## 1. Check the data

- [ ] 1.1 The user checks the category id format on the local legacy database, counts only: `select count(*) filter (where cid like '%/subject%/da/'), count(*) filter (where cid not like '%/subject%/da/' and cid not like '%/subject%/en/') from category_join`. Check: the counts are recorded here; if the second is above 0, design decision 2 is revised before task 2.1.

## 2. Endpoint

- [ ] 2.1 Add the `object-ids` GET to `AdminEditionService` with decisions 1–5, and Javadoc. Check: `mvn -B -o -DskipTests package` builds the WAR (JDK 11 container).

## 3. Tests

- [ ] 3.1 Compile the three queries offline and check their SQL filters (`EID=?`, the `CATEGORY_JOIN` join and `CID=?`); unit-test the body builder (sorted ids, empty list) and the category parser (digits, `abc`, negative, blank). Check: `mvn -B -o -Dtest='Admin*Test' test` passes.
- [ ] 3.2 Revert evidence: drop the category condition from the category query, and accept a negative category; each fails a test. Restore from copies and confirm with `cmp`. Check: logs in `/home/dgj/cumulus-loader-evidence/<run>/`.

## 4. Docs

- [ ] 4.1 `changelog.txt` entry under the unreleased version, with the `/admin/*` deployment condition. Check: `grep -n "object-ids" changelog.txt`.

## 5. Demo (legacy stack)

- [ ] 5.1 Deploy the WAR; for one edition, counts only: the number of lines from `object-ids` equals `select count(*) from object where eid = '<edition>'`; with `?category=<top category>` it equals the count of `category_join` rows for `<edition>/subject<top>/da/`; an unknown edition gives 404; `?category=abc` gives 400; `GET /admin/editions` answers as before. Check: each step behaves as written; record the result here.

## Workflow follow-up

- The PR targets `feature/cumulus-loader`.
- After merge: archive this change, then `openspec validate --specs --strict`.
