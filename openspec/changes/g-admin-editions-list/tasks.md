# Tasks

## 1. Endpoint

- [x] 1.1 Add `AdminEditionService` in `dk.kb.cop3.backend.crud.api`: `GET /admin/editions`, read-only session closed in `finally`, HQL `from Edition e order by e.id`, 500 with `editions unavailable` on a load failure. Check: `mvn -B -DskipTests package` builds `target/cop3-backend.war` (JDK 11 Maven container).
- [x] 1.2 Add the static `toJson(List<Edition>)` mapping with the five keys and `serializeNulls()`, with Javadoc on the class and the non-private methods. Check: `grep -n "toJson" src/main/java/dk/kb/cop3/backend/crud/api/AdminEditionService.java` shows one definition and its use in the resource method.

## 2. Tests

- [x] 2.1 Add `AdminEditionServiceTest` (JUnit 5, no database): the key set is exactly the five keys, an empty column gives `null`, the order is kept, `æøå` survive, an empty list gives `[]`. Check: `mvn -B -Dtest=AdminEditionServiceTest test` passes.
- [x] 2.2 Revert evidence: drop `serializeNulls()` and the null test fails; restore from a scratchpad copy and confirm with `cmp`. Check: the failing and passing test logs are in the scratchpad.

## 3. Docs

- [x] 3.1 Add `GET /admin/editions` to `changelog.txt` in its existing format, with a note that it has no auth yet. Check: `grep -n "admin/editions" changelog.txt` shows the entry.

## 4. Demo

- [x] 4.1 The user deploys the new WAR to a local cop3-backend (legacy stack or cop-docker) and runs `curl -s http://localhost:8271/<webapp>/admin/editions`. Check: 200, a JSON array, the five keys per entry, and `/editions/` still answers its RSS as before.

## 5. Review fixes

- [x] 5.1 Load the five columns with the HQL projection from design.md decision 2 instead of full entities, turn each row into a transient `Edition`, and roll back the transaction in the catch when it is active. Check: `mvn -B -o -DskipTests package` and `-Dtest=AdminEditionServiceTest` pass; `grep -n "select e.id" src/main/java/dk/kb/cop3/backend/crud/api/AdminEditionService.java` shows the projection.
- [ ] 5.3 Move the HQL into a package-private constant and add one unit test that builds a Hibernate `SessionFactory` offline from the cop3 `*.hbm.xml` mappings (dialect set, no JDBC metadata, no database), compiles that constant and checks that the five returned properties come back in the order `toEdition` expects. Check: `-Dtest=AdminEditionServiceTest` passes, and swapping two columns in the constant makes the new test fail (revert evidence).
- [ ] 5.2 The user redeploys the WAR to the legacy stack and repeats the 4.1 `curl` checks. Check: same 200 JSON list as before.
