# admin-editions-api Specification

## Purpose

Gives the loader read access to COP's edition configuration, so it can publish an edition from Cumulus without reading COP's database directly.

## Requirements

### Requirement: List editions
`GET /admin/editions` SHALL answer 200 with `Content-Type: application/json; charset=UTF-8` and a JSON array holding one object per row of COP's `edition` table, sorted by `id` in ascending order.

#### Scenario: Editions are listed
- **WHEN** the `edition` table holds the editions `/images/a` and `/books/b`
- **THEN** `GET /admin/editions` answers 200 with an array of two objects, `/books/b` first

#### Scenario: Hidden editions are listed
- **WHEN** an edition is hidden from the public, or its public-visibility flag is empty
- **THEN** it is in the list like any other edition

### Requirement: Edition entry shape
Each edition object SHALL have exactly the keys `id` (as stored), `name` (Danish name), `cumulusCatalog`, `cumulusTopCategory` (as stored) and `normalisationRule`. An empty column SHALL appear as JSON `null`; the key is never left out.

#### Scenario: Entry keys
- **WHEN** an edition has all five values set
- **THEN** its object has exactly the keys `id`, `name`, `cumulusCatalog`, `cumulusTopCategory` and `normalisationRule`

#### Scenario: Missing Cumulus configuration
- **WHEN** an edition has no Cumulus catalog
- **THEN** its object has `"cumulusCatalog": null`

#### Scenario: No editions
- **WHEN** the `edition` table is empty
- **THEN** `GET /admin/editions` answers 200 with `[]`

#### Scenario: Non-ASCII names
- **WHEN** an edition's name holds `æ`, `ø` or `å`
- **THEN** the JSON holds the same characters, encoded as UTF-8

### Requirement: The editions list changes nothing
`GET /admin/editions` SHALL NOT write to the database or to Solr.

#### Scenario: Read twice
- **WHEN** `GET /admin/editions` is called twice with no other writes in between
- **THEN** both answers are equal

### Requirement: Database failure gives a short error
When the database cannot be read, `GET /admin/editions` SHALL answer 500 with a short plain-text body. The body SHALL NOT contain a stack trace, SQL, a connection string or a password.

#### Scenario: Database down
- **WHEN** the database is unreachable
- **THEN** `GET /admin/editions` answers 500 with the body `editions unavailable`
