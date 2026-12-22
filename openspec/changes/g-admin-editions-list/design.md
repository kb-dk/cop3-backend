# Design

## Context

- Edition rows are mapped by Hibernate to `dk.kb.cop3.backend.crud.database.hibernate.Edition`. The relevant properties are `id`, `name`, `cumulusCatalog`, `cumulusTopCatagory` (spelled this way in the entity and the column) and `normalisationrule`.
- Resources live in `dk.kb.cop3.backend.crud.api`. Each opens its own Hibernate session through `HibernateUtil.getSessionFactory()`. `web.xml` registers the whole package, so a new class in it is picked up without wiring.
- JSON output: `SimpleSyndicationService` already serialises with Gson 2.10, which is a declared dependency. No JSON provider is registered with Jersey.
- Tests: `ApiTest` and most others call a live server and database (`cop_config.xml`, port 25432). There is no in-memory Jersey test harness.
- The old loader also reads `cumulus_top_catagory` as a numeric Cumulus category id (`CumulusReaderTasklet.java:471`, `Integer.parseInt`). The column is text.

## Goals / Non-Goals

**Goals:**
- One small resource that matches the code around it.
- A unit test that needs no database or server.

**Non-Goals:**
- A general admin layer, DTO framework or JSON provider for Jersey.
- Caching: the table holds tens of rows and is read once per page view in the loader.

## Decisions

1. **New class `AdminEditionService`** at `@Path("/admin/editions")`, `@Produces("application/json; charset=UTF-8")`.
   - Alternative: add a method to `EditionService`. Rejected, because its `@Path("/editions/")` regex method serves the public RSS, and new admin endpoints get their own path prefix.
2. **Query:** a five-column HQL projection, `select e.id, e.name, e.cumulusCatalog, e.cumulusTopCatagory, e.normalisationrule from Edition e order by e.id`, in a read-only session; on failure the transaction is rolled back if active, and the session is closed in `finally`.
   - Not `from Edition`: the entity's `visiblePublic` is a primitive `char` on a nullable column, so one row with NULL there would fail the whole list; full entities would also load the large `opml` and `log` texts. Review finding, 2026-12-17.
   - Each row is turned into a transient `Edition` (setters only) so `toJson` and its test stay as they are.
   - `HibernateEditionSource` exists, but it is built around the RSS formulator and its filters.
3. **Pure mapping method:** `static String toJson(List<Edition> editions)` builds one `JsonObject` per edition with the five keys, using `Gson` with `serializeNulls()`. The resource only loads and calls it.
   - This is the part the unit test covers.
   - Explicit keys (not Gson reflection on `Edition`) keep the JSON names fixed and leave the misspelt property name and the lazy `objects` set out of it.
4. **`cumulusTopCategory` is passed as stored text**, not parsed to a number. The loader validates it, so a bad value in one row does not break the whole list.
5. **Errors:** any `RuntimeException` (including `HibernateException`) while loading is logged with its stack trace and answered with 500 and the fixed body `editions unavailable`.
6. **Test:** `AdminEditionServiceTest` (JUnit 5) builds `Edition` objects in memory and checks `toJson`: key set, null values, order kept, non-ASCII text, empty list.
   - The endpoint itself is checked with `curl` against a cop3-backend running the new WAR (demo task).

## Risks / Trade-offs

- [No auth on `/admin/editions`, and hidden editions are listed] → Unlike the public lists (`HibernateEditionSource` filters `VISIBLE_TO_PUBLIC='1'`), this list includes hidden editions, so ids and names of unpublished collections are readable by anyone who reaches cop3-backend. Accepted for local use only: a network or proxy restriction on `/admin/*` is a precondition for any other deployment, until auth for `/admin/*` lands (user decision, 2026-12-17).
- [The endpoint is not covered by an automated test] → The resource has one query and one call to the tested mapping. The demo `curl` check covers the wiring. A Jersey test harness would be a new dependency, which is out of scope.
- [The edition id format, with or without a leading or trailing slash] → The id is returned exactly as stored. The loader change (G2) decides how to match it to its own edition paths.

## Open Questions

None that change what gets built.
