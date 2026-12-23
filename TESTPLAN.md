# Test Plan: Frontline Tickets API

| | |
|---|---|
| Version | 1.3 |
| Last updated | 2026-12-23 |
| Owner | Suleiman Mohammed |
| System under test | [spring-web-b-frontline-tickets](https://github.com/suleiman-baba-mohammed/spring-web-b-frontline-tickets), branch `main` |

## 1. Introduction

Frontline Tickets sells event tickets through a REST API. Its two promises to buyers are:

1. **A repeated claim never issues a second ticket.** A claim sent again with the same
   `Idempotency-Key` gets the original answer back, and no new tickets are taken.
2. **A sold-out ticket type is refused.** A claim for more tickets than are left gets a
   `409` with `code: SOLD_OUT`, and nothing is taken.

**TC-CLM-02** proves the first promise and **TC-CLM-04** the second.

This plan describes how an automated suite checks those promises, and the rest of the
API's contract, over HTTP against the running API. The API's code is not changed to make
a test pass: every test runs against the API exactly as it is on `main`.

## 2. Scope and objectives

**In scope:** all 16 operations in the API's OpenAPI description.

| Area | Operations |
|---|---|
| Events | `GET /api/events`, `POST /api/events`, `GET`, `PUT` and `DELETE /api/events/{id}` |
| Ticket types | `GET` and `POST /api/events/{eventId}/ticket-types`; `GET`, `PUT` and `DELETE /api/events/{eventId}/ticket-types/{id}` |
| Claims | `POST` and `GET /api/events/{eventId}/claims`, `GET /api/claims` (optional `buyerName`), `GET /api/claims/{claimId}`, `POST /api/claims/{claimId}/cancellation` |
| Availability | `GET /api/events/{eventId}/ticket-types/{id}/availability` |

**Objectives:**

- Every operation has a happy-path test and a test for each error it can return, except the
  in-progress `409` listed as out of scope.
- The retry-safety and sold-out tests prove the result by reading the state afterwards
  (the claims list and the availability numbers), not only by the status code.
- Every kind of response is checked for its status, its headers (`Location` on every `201`) and its
  body against a JSON Schema taken from the OpenAPI description.
- Error answers are checked for the shared error shape (`status`, `error`, `message`, `fields`),
  for a body `status` equal to the HTTP status, and for the field or code that explains the
  error where there is one. The exception is broken JSON (defect D-02).

**Out of scope:**

- Load and performance. The suite proves behaviour, not speed.
- Many claims arriving at the same moment. The API's own tests already prove its locking
  with many threads; over HTTP the timing is too uncertain to give a test that fails reliably.
- Security. The API has no authentication yet (its `DESIGN.md` lists this as a limitation).
- The `409 REQUEST_IN_PROGRESS` answer. It appears only when a retry arrives while the first
  request is still being processed, which takes milliseconds. The API's own tests cover it.
- The API's internal timers, such as the job that frees idempotency keys stuck in progress
  after one minute. A test would have to wait over a minute, and the result depends on timing.

## 3. Test approach and techniques

**Tools:** Java 21, Maven, JUnit 5, REST Assured, JSON Schema validation, Allure, Postman.

**Independent tests.** The API keeps its data in memory and shares it between tests. So no
test relies on the seed data or on another test. Each test creates the event and ticket type
it needs through the API, and uses its own buyer name and a new `Idempotency-Key`. Tests can
run in any order, and against an API that has been running for a while.

**Addresses and data kept out of the tests.** The API's address comes from `-Dapi.baseUri` (default in
`src/test/resources/config/dev.properties`). Request bodies come from JSON files in
`src/test/resources/testdata`. An id that does not exist is made by creating a resource and
deleting it, so the test does not guess a number like `999`. Claims cannot be deleted, so an
unknown claim is the id one past a claim the test has just made.

**Data-driven tests.** The invalid-input cases for each body live in JSON files. One
`@ParameterizedTest` runs each case, so a new case is a new JSON entry and not new code.

**Techniques:**

- *Equivalence partitioning:* valid input, each kind of invalid input, unknown ids, and
  conflicts are treated as separate groups, with at least one test each.
- *Boundary values:* `quantity` is tested at 0 and 1 (lower limit) and at 100 and 101
  (the configured maximum); `buyerName` at 100 and 101 characters; `Idempotency-Key` at 255
  and 256 characters; ticket `capacity` at 0 and 1; `price` at -0.01 and 0.
- *State checks after the action:* retries, refusals and cancellations are checked by
  reading the claims list and the availability afterwards.

**Ready for the coming change.** Ticket tiers will add fields and their own capacity and
price. So schemas allow extra fields, and no test compares a whole body with fixed expected values. Each test checks the
fields its behaviour depends on, so a new field breaks nothing, while a removed or renamed
field fails the tests that use it, and their names say which behaviour changed.

**Naming.** Each test has an ID (`@TmsLink`), a plain-English `@DisplayName` and an Allure
`@Feature` (the area) and `@Story` (the behaviour). This makes it possible to predict which
tests a change to the API will break.

## 4. Endpoints and expected results

From the API's OpenAPI description and `DESIGN.md`:

| Operation | Success | Errors |
|---|---|---|
| `GET /api/events` | 200, list | none |
| `POST /api/events` | 201 + `Location` | 400 (`fields`) |
| `GET /api/events/{id}` | 200 | 404 |
| `PUT /api/events/{id}` | 200 | 400, 404 |
| `DELETE /api/events/{id}` | 204 | 404 |
| `GET /api/events/{eventId}/ticket-types` | 200, list | 404 unknown event |
| `POST /api/events/{eventId}/ticket-types` | 201 + `Location` | 400, 404 |
| `GET /api/events/{eventId}/ticket-types/{id}` | 200 | 404 (also when the type belongs to another event) |
| `PUT /api/events/{eventId}/ticket-types/{id}` | 200 | 400, 404 |
| `DELETE /api/events/{eventId}/ticket-types/{id}` | 204 | 404 |
| `POST /api/events/{eventId}/claims` | 201 + `Location: /api/claims/{id}`; a replay repeats it with `Idempotent-Replayed: true` | 400 (body or missing key), 404 unknown event, 409 `SOLD_OUT` (with `remaining`), 409 `REQUEST_IN_PROGRESS` (out of scope), 422 `TICKET_TYPE_NOT_IN_EVENT`, 422 `IDEMPOTENCY_KEY_REUSED` |
| `GET /api/events/{eventId}/claims` | 200, list (cancelled claims included) | 404 |
| `GET /api/claims` | 200, list; `buyerName` narrows it | none |
| `GET /api/claims/{claimId}` | 200 | 404 |
| `POST /api/claims/{claimId}/cancellation` | 200, `CANCELLED`; repeating it changes nothing | 404 |
| `GET .../ticket-types/{id}/availability` | 200, `capacity`, `claimed`, `remaining` | 404 |

## 5. Test cases

**Precondition for every case:** the API is running at the configured base URI. *Fresh event*
means an event, and a ticket type in it, created by the test itself.

### Events

| ID | Endpoint | Scenario | Type | Precondition | Request data | Expected result |
|---|---|---|---|---|---|---|
| TC-EVT-01 | `GET /api/events` | List events | Happy | One fresh event | none | 200; JSON list; every item matches the event schema; the fresh event is in it |
| TC-EVT-02 | `POST /api/events` | Create an event | Happy | none | Valid event | 201; `Location` ends with `/api/events/{id}`; body matches the schema and echoes the request; `GET` on `Location` returns it |
| TC-EVT-03 | `POST /api/events` | Invalid event (data-driven) | Negative | none | Missing `name`, blank `name`, blank `venue`, missing `startsAt` | 400; error shape; `fields.<field>` names the problem |
| TC-EVT-04 | `GET /api/events/{id}` | Read an event | Happy | Fresh event | none | 200; schema; same values as created |
| TC-EVT-05 | `GET /api/events/{id}` | Unknown event | Negative | A deleted event's id | none | 404; error shape; message names the id |
| TC-EVT-06 | `PUT /api/events/{id}` | Update an event | Happy | Fresh event | Valid event, all fields new | 200; new name; `GET` shows the new name, venue and start |
| TC-EVT-07 | `PUT /api/events/{id}` | Invalid update (data-driven) | Negative | Fresh event | Same cases as TC-EVT-03 | 400; `fields.<field>` |
| TC-EVT-08 | `PUT /api/events/{id}` | Update an unknown event | Negative | A deleted event's id | Valid event | 404 |
| TC-EVT-09 | `DELETE /api/events/{id}` | Delete an event | Happy | Fresh event | none | 204, empty body; `GET` then returns 404 |
| TC-EVT-10 | `DELETE /api/events/{id}` | Delete an unknown event | Negative | A deleted event's id | none | 404 |
| TC-EVT-11 | `POST /api/events` | Body is not valid JSON | Negative | none | `{name` | 400 |

### Ticket types

| ID | Endpoint | Scenario | Type | Precondition | Request data | Expected result |
|---|---|---|---|---|---|---|
| TC-TT-01 | `GET .../ticket-types` | List an event's ticket types | Happy | Fresh event | none | 200; every item matches the schema and has this `eventId` |
| TC-TT-02 | `GET .../ticket-types` | Unknown event | Negative | A deleted event's id | none | 404 |
| TC-TT-03 | `POST .../ticket-types` | Create a ticket type | Happy | Fresh event | Valid ticket type | 201; `Location` ends with `/ticket-types/{id}`; schema; echoes the request |
| TC-TT-04 | `POST .../ticket-types` | Invalid ticket type (data-driven) | Negative | Fresh event | Blank `name`, missing `price`, `price` -0.01, `capacity` 0 | 400; `fields.<field>` |
| TC-TT-05 | `POST .../ticket-types` | Boundary values accepted | Boundary | Fresh event | `price` 0, `capacity` 1 | 201 |
| TC-TT-06 | `POST .../ticket-types` | Unknown event | Negative | A deleted event's id | Valid ticket type | 404 |
| TC-TT-07 | `GET .../ticket-types/{id}` | Read a ticket type | Happy | Fresh event | none | 200; schema; same values as created |
| TC-TT-08 | `GET .../ticket-types/{id}` | Ticket type of another event | Negative | Two fresh events | none | 404 |
| TC-TT-09 | `PUT .../ticket-types/{id}` | Update a ticket type | Happy | Fresh event | New name, price and capacity | 200; new values; `GET` shows them too |
| TC-TT-10 | `PUT .../ticket-types/{id}` | Invalid update (data-driven) | Negative | Fresh event | Same cases as TC-TT-04 | 400; `fields.<field>` |
| TC-TT-11 | `PUT .../ticket-types/{id}` | Update an unknown ticket type | Negative | A deleted ticket type's id | Valid ticket type | 404 |
| TC-TT-12 | `DELETE .../ticket-types/{id}` | Delete a ticket type | Happy | Fresh event | none | 204; `GET` then returns 404 |
| TC-TT-13 | `DELETE .../ticket-types/{id}` | Delete an unknown ticket type | Negative | A deleted ticket type's id | none | 404 |
| TC-TT-14 | `POST .../ticket-types` | Missing `capacity` gets field detail | Negative | Fresh event | Valid ticket type without `capacity` | 400 with `fields.capacity` (see defect D-01) |

### Claims

| ID | Endpoint | Scenario | Type | Precondition | Request data | Expected result |
|---|---|---|---|---|---|---|
| TC-CLM-01 | `POST .../claims` | Claim tickets | Happy | Fresh event | Valid claim, new key | 201; `Location` ends with `/api/claims/{id}`; schema; `status` `CONFIRMED`; `unitPrice` = the ticket type's price; `totalPrice` = that price × `quantity`; `GET` on `Location` returns it |
| TC-CLM-02 | `POST .../claims` | **Retry with the same key issues no second ticket** | Retry safety | Fresh event | Same claim and key sent twice | Both answers have the same `Location` and the same body; the second has `Idempotent-Replayed: true`; the event has exactly 1 claim; availability `claimed` equals one claim's quantity |
| TC-CLM-03 | `POST .../claims` | Same key, different request (data-driven) | Conflict | Fresh event | Key used, then reused with another quantity, or by another buyer | 422 `IDEMPOTENCY_KEY_REUSED`; still 1 claim |
| TC-CLM-04 | `POST .../claims` | **Sold-out ticket type is refused** | Conflict | Fresh event, capacity 2, both tickets claimed | Claim 1 more | 409 `SOLD_OUT`, `remaining` 0; still 1 claim; availability unchanged |
| TC-CLM-05 | `POST .../claims` | More tickets than are left | Conflict | Fresh event, capacity 3, 2 claimed | Claim 2 | 409 `SOLD_OUT`, `remaining` 1; nothing taken |
| TC-CLM-06 | `POST .../claims` | Missing `Idempotency-Key` | Negative | Fresh event | Valid claim, no key | 400; `fields.Idempotency-Key`; no claim made |
| TC-CLM-07 | `POST .../claims` | Invalid claim (data-driven) | Negative | Fresh event | `quantity` 0, `quantity` 101, missing `quantity`, blank `buyerName`, `buyerName` 101 characters, missing `ticketTypeId` | 400; `fields.<field>`; no claim made |
| TC-CLM-08 | `POST .../claims` | Boundary values accepted | Boundary | Fresh event, capacity 100 | `quantity` 1 and 100; `buyerName` 100 characters | 201 |
| TC-CLM-09 | `POST .../claims` | Unknown event | Negative | A deleted event's id | Valid claim | 404 |
| TC-CLM-10 | `POST .../claims` | Ticket type of another event | Negative | Two fresh events | Claim event A with B's ticket type | 422 `TICKET_TYPE_NOT_IN_EVENT`; `fields.ticketTypeId` |
| TC-CLM-11 | `GET /api/claims/{claimId}` | Read a claim | Happy | A fresh claim | none | 200; schema; same event, ticket type, quantity, buyer, price and total |
| TC-CLM-12 | `GET /api/claims/{claimId}` | Unknown claim | Negative | An id one past the newest claim | none | 404 |
| TC-CLM-13 | `GET .../claims` | List an event's claims | Happy | Fresh event, 2 claims | none | 200; exactly those 2 claims |
| TC-CLM-14 | `GET .../claims` | Unknown event | Negative | A deleted event's id | none | 404 |
| TC-CLM-15 | `GET /api/claims` | Find claims by buyer name | Happy | 2 claims by a new buyer, 1 by another | `buyerName` | 200; only that buyer's 2 claims |
| TC-CLM-16 | `GET /api/claims/{claimId}` | Claim kept after its event is deleted | Happy | A fresh claim; its event deleted | none | 200; the claim keeps its event name |
| TC-CLM-17 | `POST /api/claims/{claimId}/cancellation` | Cancel a claim | Happy | A fresh claim | none | 200; `CANCELLED`; `cancelledAt` set; availability `claimed` drops back |
| TC-CLM-18 | `POST /api/claims/{claimId}/cancellation` | Cancel twice | Retry safety | A cancelled claim | none | 200; same `cancelledAt`; availability unchanged |
| TC-CLM-19 | `POST /api/claims/{claimId}/cancellation` | Cancel an unknown claim | Negative | An id one past the newest claim | none | 404 |
| TC-CLM-20 | `POST .../claims` | Retry a refused claim with the same key | Retry safety | A claim refused as sold out; the earlier claim then cancelled | The refused claim and its key again | 201, not a replay; its tickets are counted |
| TC-CLM-21 | `GET /api/claims` | List every claim | Happy | A claim in each of two fresh events | none | 200; both claims are in the list |
| TC-CLM-22 | `GET .../claims` | Cancelled claim stays in the list | Happy | A cancelled claim | none | 200; the claim is listed as `CANCELLED` |
| TC-CLM-23 | `POST .../claims` | Invalid `Idempotency-Key` (data-driven) | Negative | Fresh event | Valid claim with a blank key, and with a key of 256 characters | 400; `fields.Idempotency-Key`; no claim made |
| TC-CLM-24 | `POST .../claims` | Longest allowed key | Boundary | Fresh event | Valid claim with a key of 255 characters | 201 |

### Availability

| ID | Endpoint | Scenario | Type | Precondition | Request data | Expected result |
|---|---|---|---|---|---|---|
| TC-AVL-01 | `GET .../availability` | New ticket type | Happy | Fresh event | none | 200; schema; `claimed` 0; `remaining` = `capacity` |
| TC-AVL-02 | `GET .../availability` | After a claim | Happy | Fresh event, one claim | none | `claimed` = claim's quantity; `remaining` = `capacity` − `claimed` |
| TC-AVL-03 | `GET .../availability` | Unknown ticket type | Negative | A deleted ticket type's id | none | 404 |

### Known defects

Found while reading the contract and checking the running API. The API's code may not be
changed in this lab. The test for D-01 is written as the contract says and disabled with the
defect ID, so it shows as *skipped* in the report until the defect is fixed.

| ID | Defect | Found by | Effect |
|---|---|---|---|
| D-01 | `POST .../ticket-types` without `capacity` returns 400 with the framework's default body (`timestamp`, `status`, `error`, `path`): no `message` and no `fields`. The OpenAPI description lists `capacity` as optional, and the API's other validation errors say which field is wrong. | TC-TT-14 | A client is not told what to fix. |
| D-02 | A body that is not valid JSON, or a path id that is not a number, also returns the framework's default 400 body instead of the API's error shape. | TC-EVT-11 (checks the status only) | Same as D-01; lower impact, since a client sending broken JSON has a bug of its own. |

## 6. Environment and tools

| Item | Value |
|---|---|
| API | Frontline Tickets, Spring Boot, in-memory data, port 8080 |
| Base URI | `-Dapi.baseUri`, default `http://localhost:8080` from `config/dev.properties` |
| Test project | Maven, Java 21, versions pinned in `pom.xml` |
| Libraries | JUnit 5, REST Assured, REST Assured JSON Schema validator, Jackson, Allure JUnit 5 and Allure REST Assured |
| Manual checks | Postman collection in `postman/` |
| Container | `Dockerfile` runs the suite against a given base URI |
| Pipeline | GitHub Actions on every push and once a day: starts the API from its repository, runs the suite, fails on any test failure, uploads the Allure results and report |

## 7. Deliverables

- This test plan, kept up to date as tests are added.
- The automated suite under `src/test`.
- The Postman collection.
- `Dockerfile` and `.github/workflows/api-tests.yml`.
- An Allure report from every run (pipeline artifact), plus a sample in the repository.
- A README with how to run the tests and the reasons behind the choices made.

## 8. Change history

| Version | Date | Change |
|---|---|---|
| 1.0 | 2026-12-22 | First plan, written before any test |
| 1.1 | 2026-12-22 | TC-EVT-03 also covers a blank name; change history added |
| 1.2 | 2026-12-23 | TC-CLM-20 to TC-CLM-22 added; TC-CLM-01 checks the price; TC-EVT-06 checks every field; in-progress 409 listed as out of scope |
| 1.3 | 2026-12-23 | TC-CLM-23 and TC-CLM-24 added; TC-CLM-02 compares the whole answer; TC-CLM-03 also tries another buyer; reads check every saved value |
