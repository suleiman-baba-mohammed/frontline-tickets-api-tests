# Frontline Tickets API tests

Automated API tests for the
[Frontline Tickets API](https://github.com/suleiman-baba-mohammed/spring-web-b-frontline-tickets),
written with REST Assured and JUnit 5 and reported with Allure. The tests talk to the running
API over HTTP. The API's code is not part of this repository and is never changed to make a
test pass.

What is tested, and how, is in [TESTPLAN.md](TESTPLAN.md).

## Requirements

- Java 21 and Maven 3.9 or later
- The Frontline Tickets API, running (by default on `http://localhost:8080`)
- Optional: Docker, to run the suite in a container
- Optional: Node.js, for the Allure command-line tool (`npm install -g allure`)
- Optional: Postman, for the collection in `postman/`

## Running the tests

Start the API from its own repository:

```bash
mvn spring-boot:run
```

Then, in this repository:

```bash
mvn clean verify
```

To test an API somewhere else, pass its address:

```bash
mvn clean verify -Dapi.baseUri=http://staging.example.com:8080
```

Without `-Dapi.baseUri`, the address in `src/test/resources/config/dev.properties` is used.

### In Docker

The image holds the tests only; the API must already be running.

```bash
docker build -t frontline-api-tests .
docker run --rm --network host frontline-api-tests -Dapi.baseUri=http://localhost:8080
```

The container's exit code is Maven's, so it is not zero when any test fails.

### The Allure report

Each run writes its results to `target/allure-results`. To turn them into a report:

```bash
allure generate target/allure-results
```

This writes one file, `allure-report/index.html` (settings in `allurerc.mjs`). A report from a
full run is kept in [docs/sample-allure-report.html](docs/sample-allure-report.html): download
it and open it in a browser.

Tests are grouped by area (`@Feature`) and behaviour (`@Story`). Each test carries its test case
ID from the plan (`@TmsLink`), and every request and response is attached to it.

### Postman

Import `postman/frontline-tickets.postman_collection.json` into Postman and run it with the
Collection Runner. The requests run in order and pass ids along in collection variables: create
an event and a ticket type, claim, retry, sell out, cancel, then clean up. Change `baseUrl` in
the collection's variables to test another environment.

## The pipeline

`.github/workflows/api-tests.yml` runs on every push to this repository, once a day, and by hand
from the Actions tab. A change to the API does not start it at once: that would need a workflow
in the API's repository, which this project may not change. The daily run catches such a change
within a day. Each run:

1. Checks out this repository, and the API's repository into `api/`.
2. Builds the API and starts it, then waits until it answers.
3. Builds the Docker image and runs the suite in it against the API.
4. Generates the Allure report and uploads it, with the raw results and the API's log,
   as artifacts of the run.

A failing test fails step 3 and so the run. The report steps use `if: ${{ !cancelled() }}`, so the
report is still published when tests fail, but they cannot turn a failed run green. Nothing in
the pipeline ignores test failures.

Proof, from two runs of the same suite:

- [A passing run](https://github.com/suleiman-baba-mohammed/frontline-tickets-api-tests/actions/runs/51095490300):
  every step green, report uploaded.
- [A failing run](https://github.com/suleiman-baba-mohammed/frontline-tickets-api-tests/actions/runs/51096066084),
  from a throwaway branch where TC-CLM-04 expected `remaining: 1` instead of `0`: the test step
  failed, the run is marked failed, and the report was still uploaded.

## Project layout

```text
src/test/java/com/frontline/apitests/
  base/BaseApiTest          shared set-up: log a request and response only when a check fails
  config/TestConfig         where the API is: -Dapi.baseUri, else config/dev.properties
  specs/RequestSpecs        settings every request shares (base URI, JSON, Allure filter)
  specs/ResponseSpecs       what every error answer shares (shape, matching status)
  models/                   test data shapes: ResourceData (one data file), BodyCase (one case)
  utils/                    paths, schema names, TestData (what to send), Fixtures (set-up)
  tests/events/             one class per area of the API
  tests/tickettypes/
  tests/claims/             create, read and cancel claims
  tests/availability/
src/test/resources/
  config/dev.properties     default base URI
  testdata/*.json           request bodies, invalid cases and boundary cases
  schemas/*.json            JSON Schema for every response body
  allure.properties         where Allure writes its results
```

## Test note and rationale

### What is covered

All 16 operations in the API's OpenAPI description, with a happy path and the errors each one
can return, except the in-progress `409` (see *Not covered*): 52 test cases (43 tests and
9 data-driven tests), which make 74 runs. One run is
skipped on purpose (see *Known defects*). The full list is in
[TESTPLAN.md](TESTPLAN.md#5-test-cases).

### The two promises, and proof that their tests can fail

- **TC-CLM-02** sends the same claim with the same `Idempotency-Key` twice. It checks that the
  second answer repeats the first one's whole body and `Location`, marked `Idempotent-Replayed: true`. It then reads the state
  afterwards: the event has exactly one claim, and availability counts its tickets once.
- **TC-CLM-04** fills a ticket type and asks for one more ticket. It expects `409 SOLD_OUT` with
  `remaining: 0`, and checks that the claim count and availability did not change.
  **TC-CLM-05** asks for more than are left and expects the right `remaining`.

To prove the suite notices a broken API, I ran it against copies of the API with one fault each,
built outside this repository:

| Change made to a copy of the API | Tests that failed |
|---|---|
| Ignore the saved answer for a repeated key, so a retry issues new tickets | TC-CLM-02 only |
| Answer a retry with the right claim but the wrong quantity | TC-CLM-02 only |
| Ignore the buyer when a key is reused, so another buyer gets the first one's claim | TC-CLM-03 only |
| Accept a blank key, or one that is too long | TC-CLM-23 only |
| Remove the capacity check, so any quantity is issued | TC-CLM-04, TC-CLM-05 and TC-CLM-20 |
| Keep a refused claim's key locked | TC-CLM-20 only |
| Charge 1.50 instead of the ticket type's price | TC-CLM-01 and TC-CLM-11 |
| Show the wrong quantity and total when a claim is read | TC-CLM-11 only |
| Answer a ticket type update with the new price but save the old one | TC-TT-09 only |
| Leave cancelled claims out of the event's list | TC-CLM-22 only |
| Return an empty list from `GET /api/claims` without a filter | TC-CLM-21 only |
| Ignore the new venue when an event is updated | TC-EVT-06 only |
| Send no `Location` for a claim | TC-CLM-01 and TC-CLM-02 |
| Put status 0 in the error bodies | every test that checks an error body |

Against an unchanged copy, every test passes except the one skipped on purpose.

### Choices and why

- **Each test makes its own data.** The API keeps data in memory and shares it between tests, so a
  test creates its own event, ticket type, buyer name and key. Tests never depend on the seed data
  or on each other's order, and the suite can run again against the same API without a restart.
- **Unknown ids are created, not guessed.** An "unknown event" is one the test created and
  deleted, so it is certain not to exist. Claims cannot be deleted, so an unknown claim is the id
  one past a claim the test just made. This assumes no other client creates a claim at the same
  moment, which holds for a test API.
- **Addresses and data are kept out of the tests.** The address comes from `-Dapi.baseUri` or
  `dev.properties`; bodies, invalid cases and boundary cases come from `testdata/*.json`; paths
  and schema names are named constants in one place. The API's limits of 100 tickets per claim
  and 255 characters per key are named constants in `CreateClaimTest`, so a change to either
  means a change there.
- **Data-driven invalid input.** Each invalid case is "the valid body with one thing broken", read
  from JSON. Adding a case is a new JSON entry, not new code.
- **Bodies checked against JSON Schema, not compared whole.** The schemas copy the field names and
  types from the OpenAPI description and require every field the API always sends. They allow
  extra fields, because ticket tiers will add some. Each test then checks only the values its
  behaviour depends on. TC-CLM-02 does compare two whole answers, the claim and its retry: a new
  field would be in both.
- **Error shapes checked on every error.** Error answers are validated against the shared error schema
  (`status`, `error`, `message`, `fields`), and the `status` in the body must match the HTTP
  status. Tests for a 400, 409 or 422 also check the field or `code` that explains the error.
  The one exception is broken JSON (defect D-02).
- **Prices compared as numbers.** REST Assured is set to read decimals as `BigDecimal`, so a price
  of `150.00` is not rounded, and `120` and `120.00` compare as equal.

### Known defects

Found while testing; the API's code may not be changed here.

- **D-01:** `POST .../ticket-types` without `capacity` returns the framework's default 400 body
  (no `message`, no `fields`), although the OpenAPI description lists `capacity` as optional.
  TC-TT-14 checks for the API's error shape and would fail on this, so it is disabled with the
  defect ID and shows as *skipped* in the report.
- **D-02:** a body that is not valid JSON, or a path id that is not a number, also gets the
  framework's default 400 body. TC-EVT-11 sends broken JSON and checks only the status, so it
  passes. The path id has no test.

### Not covered, and why

- **Claims arriving at the same moment.** Over HTTP the timing is not under the test's control,
  so a race test would pass or fail by luck. The API's own `ClaimConcurrencyTest` covers this.
- **The `409 REQUEST_IN_PROGRESS` answer.** It appears only when a retry arrives while the first
  request is still being processed, which takes milliseconds. The API's own
  `ClaimInProgressTest` covers it.
- **The clean-up of stuck keys.** It frees a key one minute after a request hangs; a test would
  wait over a minute, and the result depends on timing.
- **Load, performance and security.** Out of scope for this suite (see the test plan).

### Predicting what a change breaks

Each test checks one behaviour and is named after it, so a change to the API points to the tests
it breaks. For example:

- Renaming `remaining` in the sold-out error fails TC-CLM-04 and TC-CLM-05, the two tests that
  read it. The error schema does not require `remaining`, because only the sold-out error has it,
  so no other test notices.
- Making a replay answer `200` instead of `201` fails only TC-CLM-02, the one test that sends
  a replay.
- Adding fields for ticket tiers to the responses breaks nothing, because the schemas allow extra
  fields. Making a new field required in the ticket type request fails every test that creates
  a ticket type, which is most of the suite, until the test data has it.
