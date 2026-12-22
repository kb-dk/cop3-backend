## ADDED Requirements

### Requirement: List an edition's object ids
`GET /admin/editions/{medium}/{collection}/{year}/{month}/{edition}/object-ids` SHALL answer 200 with `text/plain; charset=UTF-8`, each object id once, one per line, sorted in the database's order, holding every object of the edition `/{medium}/{collection}/{year}/{month}/{edition}` in the database, and nothing else. An edition without objects SHALL give an empty body.

#### Scenario: Edition with objects
- **WHEN** the edition has objects
- **THEN** the body lists exactly their ids, each once, one per line

#### Scenario: Edition without objects
- **WHEN** the edition exists and has no objects
- **THEN** the answer is 200 with an empty body

### Requirement: Object ids of one category
With `?category=<N>`, the list SHALL hold only the edition's objects linked to the category `<edition>/subject<N>/da/`, which includes the objects of all its subcategories.

#### Scenario: Category with objects
- **WHEN** `category` names a category of the edition that has linked objects
- **THEN** the body lists exactly those objects' ids, each once, even when the database holds a link twice

#### Scenario: Unknown category
- **WHEN** no object of the edition is linked to that category
- **THEN** the answer is 200 with an empty body

### Requirement: Errors of the object list
An edition that does not exist SHALL give 404 with the plain-text body `edition not found`. A `category` that is not a whole number in the 32-bit integer range SHALL give 400 with the plain-text body `category must be a whole number`. A database failure SHALL give 500 with the plain-text body `object ids unavailable`. No answer SHALL contain a stack trace, SQL or connection details.

#### Scenario: Unknown edition
- **WHEN** the edition does not exist
- **THEN** the answer is 404 `edition not found`

#### Scenario: Bad category
- **WHEN** `category` is `abc`
- **THEN** the answer is 400 `category must be a whole number`

### Requirement: The object list changes nothing
Listing object ids SHALL NOT write to the database or Solr.

#### Scenario: Read only
- **WHEN** the list is requested
- **THEN** the database and Solr are unchanged
