# admin-object-deletion Specification

## Purpose

Lets the loader delete one COP object, from the database and from Solr, without losing user content and with calls that are safe to repeat.

## Requirements

### Requirement: Delete one object
`DELETE /admin/objects/{medium}/{collection}/{year}/{month}/{edition}/{id}` SHALL delete the object whose id is `/{medium}/{collection}/{year}/{month}/{edition}/{id}` from the database, together with its category links, and its document from Solr, and answer 204 with no body. Existing audit trail rows SHALL stay, and the delete SHALL add one audit trail row with the object's last MODS, marked deleted.

#### Scenario: Object deleted
- **WHEN** the object exists and has no comments or tags
- **THEN** the answer is 204, the object and its category links are gone from the database, a Solr query for its id finds nothing, its earlier audit trail rows are still there, and one new audit trail row holds its last MODS with the deleted mark

#### Scenario: Other objects untouched
- **WHEN** an object is deleted
- **THEN** every other object in the same edition and category is still in the database and in Solr

### Requirement: Only object ids
A delete SHALL answer 404 and change nothing in the database or in Solr when the last path segment is not `object` followed by digits, so other documents in the same Solr core, such as categories (`subject<N>`), cannot be deleted through this endpoint.

#### Scenario: Category id
- **WHEN** a delete names `.../subject203`
- **THEN** the answer is 404, and the Solr document with that id is still there

### Requirement: Repeating a delete
A delete of an id that is not in the database SHALL answer 204 and SHALL still remove any Solr document with that id.

#### Scenario: Unknown object
- **WHEN** no object has the id
- **THEN** the answer is 204, no row is deleted from `OBJECT` or `CATEGORY_JOIN`, and no audit trail row is added

#### Scenario: Leftover Solr document
- **WHEN** the database has no object with the id but Solr still has a document with it
- **THEN** the answer is 204 and the Solr document is gone

### Requirement: Objects with user content are kept
A delete SHALL answer 409 with a fixed plain-text body and change nothing when the object has at least one comment or at least one tag in the COP database.

#### Scenario: Object has a comment
- **WHEN** a comment refers to the object
- **THEN** the answer is 409 with the body `object has comments`, and the object is still in the database and in Solr

#### Scenario: Object has a tag
- **WHEN** a tag is attached to the object
- **THEN** the answer is 409 with the body `object has tags`, and the object is still in the database and in Solr

### Requirement: Solr failure leaves the object
When Solr does not confirm the delete, the answer SHALL be 502 with the plain-text body `search index unavailable`, and the object SHALL still be in the database, so the same call can be repeated.

#### Scenario: Solr down
- **WHEN** Solr cannot be reached during a delete
- **THEN** the answer is 502, the object, its category links and its audit trail are as before the call, and a later repeat of the call, with Solr up, answers 204

### Requirement: Errors and logging
A database failure SHALL answer 500 with the plain-text body `delete failed`. No answer from this endpoint SHALL contain a stack trace, SQL, a Solr URL or connection details. Each delete SHALL log one line with the object id and the outcome; control characters and line separators in the id SHALL NOT reach the log.

#### Scenario: Database failure
- **WHEN** the database fails during a delete
- **THEN** the answer is 500 with the body `delete failed`, and the log holds the object id and the error

### Requirement: Existing endpoints unchanged
The new endpoint SHALL NOT change any existing path, payload or status code.

#### Scenario: Existing reads still work
- **WHEN** the new WAR is deployed
- **THEN** `GET /admin/editions`, `/editions/` and an object's syndication URL answer as before
