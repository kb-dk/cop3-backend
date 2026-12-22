# Design

## Context

- `AdminEditionService` (`@Path("/admin/editions")`) answers `GET /admin/editions` with a read-only session, a projection query, rollback on failure and fixed plain-text errors.
- Objects carry their edition in `OBJECT.EID` (`Object.edition`). Category links are `CATEGORY_JOIN(OID, CID)` (`Object.categories`, many-to-many to `Category`).
- Category ids come from the MODS that the loader sends: the category path lists every ancestor, each as an `href` `../../subject<N>/da/` (and `/en/`), which `ObjectFromModsExtractor.insertPresentCategories` turns into `<edition>/subject<N>/da/` and links; `subject0` is skipped. So an object is linked to all categories above it.
- Tests: JUnit 5, no database; `AdminEditionQueryTest` compiles HQL offline against the `*.hbm.xml` mappings.

## Goals / Non-Goals

**Goals:** one cheap, read-only list the loader can diff against Cumulus.

**Non-Goals:** streaming or paging; filtering by more than one category; returning anything but ids.

## Decisions

1. **A second GET method on `AdminEditionService`**, `@Path("{medium}/{collection}/{year}/{month}/{edition}/object-ids")`, all segments `String`, the edition id built as `/` + the five joined. *Alternative:* a new resource class; rejected, the path is under `/admin/editions` and the class already has the session pattern.
2. **Projection queries returning ids only:** `select o.id from Object o where o.edition.id = :e order by o.id`, and with a category `select distinct o.id from Object o join o.categories c where o.edition.id = :e and c.id = :c order by o.id` (`distinct`: the `CATEGORY_JOIN` mapping has no key, so old data may hold a link twice) with `:c = <edition>/subject<N>/da/`. No entity load (the NULL `DELETED` trap). The `da` link is enough: the MODS always writes both languages for the same node.
3. **Edition existence:** `select count(e) from Edition e where e.id = :e`; 0 → 404. This tells a missing edition from an empty one, which the loader needs (an empty list for a missing edition would look like "nothing to delete").
4. **`category` read as a `String` query parameter** and parsed with `Integer.parseInt`, so a bad value gives the spec's 400 body instead of Jersey's default 404. No range rule: the loader sends only ids it has checked.
5. **Body built as one `String`** with `\n` after each id; about 1 MB for 20,000 objects. *Alternative:* `StreamingOutput`; rejected until an edition is shown to be much larger.
6. **Tests:** the queries compiled offline (with the SQL filter checked). The answer logic is a static method over a small store interface, as `AdminObjectService.delete` is, so 200, empty, 404, 400 and 500 are unit-tested with a fake. The real list is proven in the demo against the legacy stack.
7. **Plain text, not JSON:** the least code in cop3-backend. The loader adapts (its `Accept` header, a query string, reading line by line).

## Risks / Trade-offs

- [Category id format differs in older data, e.g. no `/da/` suffix or links written by the old loader] → the category list would miss objects, and the loader would see fewer COP ids, so fewer candidates: the safe direction. Task 1.1 checks the format on the local copy.
- [Sorting follows the database's collation] → the loader treats the list as a set, so order is only for people reading it.
- [A large edition (luftfoto) gives a body of tens of MB] → built as one `String`, about 50 bytes per id; acceptable for an admin call. The loader reads it line by line.
- [No authentication] → anyone reaching cop3-backend can list object ids (not personal data). Same proxy condition as the rest of `/admin/*`.

## Migration Plan

Deploy the new WAR; rollback is the previous WAR. Nothing in the database changes.
