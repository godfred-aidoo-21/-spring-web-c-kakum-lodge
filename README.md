# Kakum Lodge: Cabins API

The Spring Boot API (Spring Boot 4.1, JDK 21) that Kakum Lodge uses to manage cabins and
bookings, extended with a **retry-safe book-a-cabin feature** for guests. It stores data in
memory.

- [Running it](#running-it)
- [Endpoints](#endpoints)
- [File structure](#file-structure)
- [Design rationale](#design-rationale)
- [Test notes](#test-notes)

The full API design note (resource model, URIs, verbs, status codes and exactly what happens when
the same request is sent twice) is in [docs/API-DESIGN.md](docs/API-DESIGN.md).

## Running it

Needs JDK 21 and Maven.

```bash
mvn spring-boot:run      # starts the API on http://localhost:8080
mvn test                 # runs all tests
```

The API description is at `http://localhost:8080/swagger-ui.html`. A copy of the OpenAPI spec,
including every status code and the `ApiError` error shape, is in [docs/openapi.yaml](docs/openapi.yaml).

### Settings

Set in `src/main/resources/application.properties`, so they can change without a rebuild:

| Property | Default | What it controls |
| --- | --- | --- |
| `lodge.time-zone` | `Africa/Accra` | The time zone that decides what "today" is |
| `lodge.currency` | `GHS` | The currency prices are quoted in |
| `lodge.idempotency-key-ttl` | `24h` | How long a booking's `Idempotency-Key` is remembered |

## Endpoints

### Front desk (unchanged)

| Method | Path | What it does |
| --- | --- | --- |
| GET | `/api/cabins` | List the cabins |
| GET | `/api/cabins/{id}` | Fetch one cabin |
| POST | `/api/cabins` | Add a cabin |
| PUT | `/api/cabins/{id}` | Change a cabin |
| DELETE | `/api/cabins/{id}` | Remove a cabin |
| GET | `/api/bookings` | List bookings (optional `?cabinId=`) |
| GET | `/api/bookings/{id}` | Fetch one booking |
| POST | `/api/bookings` | Make a booking |
| PUT | `/api/bookings/{id}` | Change a booking |
| DELETE | `/api/bookings/{id}` | Cancel a booking |

### New

| Method | Path | What it does |
| --- | --- | --- |
| POST | `/api/cabins/{cabinId}/bookings` | **Book a cabin.** Requires an `Idempotency-Key` header. Returns `201` with `Location`; a repeat of the same request returns the same booking (`Idempotent-Replayed: true`) and never creates a duplicate. `409` if the dates overlap an active booking. |
| GET | `/api/bookings/{id}/history` | Every change to a booking, oldest first, including after it is cancelled |
| GET | `/api/cabins/{cabinId}/availability?from=&to=` | Booked date ranges and, if free, a price quote |

### Example

```bash
curl -i -X POST http://localhost:8080/api/cabins/2/bookings \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: <client-generated-uuid>" \
  -d '{"checkIn":"2027-02-10","checkOut":"2027-02-13","guests":3,"guestName":"Ama Mensah","phone":"0244000111"}'
```

Send the same command again with the same key: you get the same booking back, not a new one.

**Input limits:** `guestName` at most 100 characters, `phone` at most 20, a stay of at most 90
nights. Anything over a limit is rejected with `400` and the field that is wrong.

## File structure

```
kakum-lodge/
├── pom.xml                                           Maven build and dependencies
├── README.md                                         Project overview
├── docs/
│   ├── API-DESIGN.md                                 API design note
│   └── openapi.yaml                                  OpenAPI spec
└── src/
    ├── main/resources/
    │   └── application.properties                    App and lodge settings
    ├── main/java/com/kakum/lodge/
    │   ├── LodgeApiApplication.java                  Starts the application
    │   ├── config/
    │   │   ├── LodgeProperties.java                  Typed lodge settings
    │   │   ├── ClockConfig.java                      Clock in the lodge time zone
    │   │   └── OpenApiConfig.java                    API title and description
    │   ├── controller/
    │   │   ├── CabinController.java                  Cabin endpoints
    │   │   ├── BookingController.java                Front-desk booking endpoints
    │   │   ├── CabinBookingController.java           Guest booking and availability endpoints
    │   │   └── BookingHistoryController.java         Booking history endpoint
    │   ├── service/
    │   │   ├── CabinService.java                     Cabin logic
    │   │   ├── BookingService.java                   Front-desk booking logic
    │   │   ├── CabinBookingService.java              Retry-safe booking, overlap check, availability
    │   │   ├── BookingHistoryService.java            Records and reads booking history
    │   │   ├── BookingHistoryImporter.java           Adds history for existing bookings at startup
    │   │   └── BookingMapper.java                    Converts models to response DTOs
    │   ├── repository/
    │   │   ├── CabinRepository.java                  Stores cabins
    │   │   ├── BookingRepository.java                Stores bookings
    │   │   ├── BookingHistoryRepository.java         Stores history events (append-only)
    │   │   └── IdempotencyRepository.java            Stores idempotency keys (expiring)
    │   ├── model/
    │   │   ├── Cabin.java                            A cabin
    │   │   ├── Booking.java                          A booking and its agreed price
    │   │   ├── BookingEvent.java                     One history entry
    │   │   └── IdempotencyRecord.java                A key and the booking it created
    │   ├── pricing/
    │   │   ├── PricingPolicy.java                    Pricing interface
    │   │   ├── FlatRatePricingPolicy.java            Same rate every night
    │   │   ├── PriceQuote.java                       Price breakdown and total
    │   │   ├── NightlyRate.java                      Rate for one night
    │   │   └── Money.java                            Rounding to 2 decimal places
    │   ├── validation/
    │   │   ├── MaxStay.java                          Maximum stay length rule
    │   │   └── MaxStayValidator.java                 Checks the maximum stay length
    │   ├── dto/
    │   │   ├── CabinRequest.java                     Cabin input
    │   │   ├── CabinResponse.java                    Cabin output
    │   │   ├── BookingRequest.java                   Front-desk booking input
    │   │   ├── BookingResponse.java                  Front-desk booking output
    │   │   ├── CabinBookingRequest.java              Guest booking input
    │   │   ├── CabinBookingResponse.java             Guest booking output with price
    │   │   ├── PriceResponse.java                    Price output
    │   │   ├── BookingResult.java                    Booking plus replay flag
    │   │   ├── BookingEventResponse.java             History event output
    │   │   └── AvailabilityResponse.java             Availability output
    │   ├── exception/
    │   │   ├── NotFoundException.java                404
    │   │   ├── BadRequestException.java              400 with field detail
    │   │   ├── ConflictException.java                409
    │   │   └── IdempotencyKeyReusedException.java    422
    │   └── web/
    │       └── GlobalExceptionHandler.java           Turns exceptions into error responses
    └── test/java/com/kakum/lodge/
        ├── CabinApiTest.java                         Cabin endpoint tests
        ├── BookingApiTest.java                       Front-desk booking tests
        ├── CabinBookingApiTest.java                  Guest booking tests
        ├── CabinBookingConcurrencyTest.java          Simultaneous request tests
        ├── BookingHistoryApiTest.java                History endpoint tests
        ├── AvailabilityApiTest.java                  Availability endpoint tests
        ├── LodgePropertiesTest.java                  Settings tests
        ├── FixedClockConfig.java                     Fixed "today" for tests
        ├── pricing/FlatRatePricingPolicyTest.java    Pricing tests
        ├── repository/
        │   ├── BookingHistoryRepositoryTest.java     History store tests
        │   └── IdempotencyRepositoryTest.java        Key expiry tests
        └── service/
            ├── CabinBookingServiceTest.java          Guest booking unit tests (Mockito)
            ├── BookingHistoryServiceTest.java        History unit tests (Mockito)
            ├── BookingHistoryImporterTest.java       Startup import unit tests (Mockito)
            └── BookingServiceTest.java               Front-desk unit tests (Mockito)
```

---

## Design rationale

### 1. Retry safety: a client-supplied `Idempotency-Key`

**The problem:** a guest's app times out on a slow request and sends it again. If the first
request actually succeeded, the lodge gets two bookings.

**The choice:** the client generates one key per booking attempt and sends it on every retry. The
server stores the key together with a fingerprint of the request and the booking it created. A
retry with the same key gets the original booking back instead of a new one.

**Why this and not the alternatives**

| Alternative | Why it was not chosen |
| --- | --- |
| Detect duplicates by comparing booking details | Two genuinely separate requests can have identical details, and a real retry would collide with its own first booking and get a confusing `409`. Only the client knows whether a request is "the same attempt", and the key says so explicitly. |
| Use `PUT` with a client-chosen booking ID | That would mean a second ID scheme next to the front desk's server-generated IDs, and clients would have to pick unique IDs. A header keeps one ID space and is the established convention (Stripe, IETF `Idempotency-Key` draft). |
| Rely on the overlap check alone | It blocks a second booking for the same dates, but the retry then gets a `409` for its own booking, so the guest is told the booking failed when it actually succeeded. |

**Details that make it hold up**
- **The fingerprint is built from the parsed request, not the raw JSON**, so a retry with
  reordered fields or extra spaces is still recognised as the same request.
- **Only successes are stored.** A request that failed created nothing, so a retry is evaluated
  fresh. If the clashing booking has been cancelled in the meantime, the retry can succeed.
- **Two locks, always in the same order (key, then cabin).** The key lock stops the same request
  being processed twice at once. The cabin lock stops two different requests both passing the
  overlap check. Taking them in a fixed order means they can never deadlock.
- **All checks run first, then one commit step** writes the booking, its history event and the
  key record together, while both locks are held. A retry can never find a booking without its
  key, or a key without its booking.
- **Bounded memory.** Keys are remembered for 24 hours (configurable) and expired keys are
  removed, and keys share a fixed set of 256 locks. A client sending endless new keys cannot
  make either grow without limit.

### 2. Status codes

| Code | Why |
| --- | --- |
| **201 + `Location`** | A booking resource was created. `Location` points to the canonical `/api/bookings/{id}`, so guests and the front desk share one URI per booking. |
| **201 on a replay** (with `Idempotent-Replayed: true`) | A client usually retries because it never saw the first response. Returning exactly what it missed means it needs no special handling. The header lets anyone who cares tell the two apart. |
| **409 Conflict** | The request is valid, but it clashes with the current state of the resource (the cabin is taken). That is exactly what 409 means, and the client can react by offering other dates. |
| **422 Unprocessable Content** | The request is well-formed, but the key was already used for different content. This is a client bug, not a scheduling clash, so it gets a different code from 409 and the client can tell "dates taken" apart from "I reused a key". |
| **400 with field detail** | Bad input, including service-level rules (date in the past, too many guests, missing key). Every 400 says which field is wrong, using the existing `ApiError` shape, so clients parse one error format. |
| **404** | Unknown cabin, or history for a booking that never existed. |

### 3. Ready for seasonal pricing without a rewrite

The manager said the nightly rate will soon depend on the dates booked. The design already
expects that:

- **Pricing is a strategy behind an interface.** `PricingPolicy.quote(cabin, checkIn, checkOut)`
  is the only place prices are worked out. Today `FlatRatePricingPolicy` charges the cabin's
  nightly rate. Seasonal pricing becomes one new class (e.g. `SeasonalPricingPolicy`) registered
  instead of the flat one. Nothing else in the code has to change.
- **The price is already per night.** Responses list each night with its own rate. When seasons
  arrive, the nights just start showing different numbers. No URI, status code, DTO or client
  change is needed.
- **The price is frozen at booking time** and stored on the booking and in each history
  snapshot. Changing rates or introducing seasons never changes what an existing guest agreed to
  pay, and a disputed stay can be reconstructed with the exact price that applied.
- **Money is `BigDecimal` at 2 decimal places**, with currency as an explicit field, so summing
  many differently priced nights is exact.

### 4. History is never lost

The manager wants any disputed stay to be reconstructable. Every change (guest create, front-desk
create, update and cancel) appends an event with a full snapshot of the booking to a store that
has no update or delete. Bookings that existed before history began get an `IMPORTED` event
instead of a made-up `CREATED`, because history must never claim something we did not see.
The front-desk endpoints write these events too, without changing their responses.

### 5. Leaving the front desk alone

The front desk depends on `/api/bookings` as it is today, and the original tests pin that
behaviour down. The guest feature therefore has its own endpoint, `POST /api/cabins/{cabinId}/bookings`,
which shares the same booking store and ID space. The front desk sees guest bookings
immediately, and the guest endpoint checks for clashes against front-desk bookings too. The only
change to the front-desk code is that it now records history.

### 6. Improvement beyond the brief: availability check

`GET /api/cabins/{cabinId}/availability?from=&to=` returns the booked date ranges in a window
and, when the cabin is free, the same per-night price quote a booking would get.

**Value to the business and to API consumers**
- **Fewer failed bookings.** A guest app can show which dates are taken and what the stay will
  cost *before* the guest commits, instead of finding out through a `409`.
- **Price transparency.** The guest sees the per-night breakdown up front. When seasonal pricing
  arrives, this is where guests will see why some nights cost more.
- **The front desk can answer "is it free?"** without making trial bookings.
- **Safe to expose.** It returns dates only, never other guests' names or phone numbers. It is
  marked `Cache-Control: no-store`, and it is documented as a snapshot, not a reservation: the
  booking endpoint is still the only authority, so a race still ends in a clean `409`.

---

## Test notes

Run everything with `mvn test`. **75 tests, all passing**, including the 14 original tests,
which are unchanged.

### How the tests are organised

| Kind | Files | What it proves |
| --- | --- | --- |
| **Unit (JUnit 5 + Mockito)** | `service/CabinBookingServiceTest`, `service/BookingHistoryServiceTest`, `service/BookingServiceTest`, `service/BookingHistoryImporterTest`, `repository/BookingHistoryRepositoryTest`, `repository/IdempotencyRepositoryTest`, `pricing/FlatRatePricingPolicyTest` | The logic in isolation: what gets saved, in what order, what is never touched when a request fails, and when keys expire. Repositories, pricing and the clock are mocked or fixed. |
| **Settings** | `LodgePropertiesTest` | Time zone and currency come from properties, not code. |
| **API (MockMvc, full Spring context)** | `CabinBookingApiTest`, `BookingHistoryApiTest`, `AvailabilityApiTest` | The real HTTP contract: status codes, `Location` and `Idempotent-Replayed` headers, JSON bodies and the `ApiError` shape with field detail. |
| **Concurrency (real service, 10 threads)** | `CabinBookingConcurrencyTest` | The locks work. Mocks cannot show this, so it runs against the real service. |
| **Original contract** | `BookingApiTest`, `CabinApiTest` | The front-desk endpoints behave exactly as before. |

"Today" is fixed at **2027-01-01 (Africa/Accra)** through `FixedClockConfig` (API tests) and
`Clock.fixed(...)` (unit tests), so date rules give the same result every run.

### What is covered

**Happy path**
- Booking returns `201`, `Location: /api/bookings/{id}` and the per-night price (3 × 900.00 = 2700.00 GHS).
- The front desk can read the guest booking at the `Location` URI.
- A stay can start on another stay's check-out day.
- A cancelled booking's dates can be booked again.

**Every error path**

| Status | Cases tested |
| --- | --- |
| 400 | missing `Idempotency-Key`; malformed key; invalid body (field detail for every field); check-in in the past; check-out not after check-in; more guests than the cabin sleeps; malformed JSON; availability with `to` before `from`, `from` in the past, more than 90 nights, a badly formatted date or a missing parameter |
| 404 | unknown cabin (booking and availability); history of a booking that never existed |
| 409 | overlapping dates, with the clashing range in the message |
| 422 | same key reused with a different request |

**Retry safety**
- The same request sent twice returns the same booking with `Idempotent-Replayed: true`, and the
  cabin has exactly one new booking (API test). The unit test also confirms `save()` is called
  only once.
- The same data with fields reordered and extra spaces in the name and phone is treated as a
  retry, not a new request.
- A failed request stores nothing (unit test: on `409`, the history and key store are never
  touched).

**Concurrency**
- 10 identical requests (same key) at the same moment create **one** booking.
- 10 different requests (different keys) for the same dates at the same moment give **one**
  `201` and **nine** `409`s.
- *Check that these tests can fail:* with the locks temporarily removed from the service, both
  tests failed on every run (up to 10 bookings created instead of 1). The locks were then
  restored.

**History**
- Seed bookings start with an `IMPORTED` event.
- Guest create, then front-desk update, then cancel gives `CREATED`, `UPDATED`, `CANCELLED`, and
  the history is still readable after the booking itself returns `404`.
- Front-desk creates are recorded. A front-desk update keeps the agreed price only when the
  cabin and dates are unchanged.
- The startup import skips bookings that already have history, so it never duplicates events.

**Input limits and key expiry**
- A name over 100 characters, a phone over 20, or a stay over 90 nights returns `400` with the
  field. The 90-night limit is also enforced when the service is called directly.
- A key is remembered within its lifetime, is forgotten after it, and expired keys are removed
  when new ones are saved.

**Pricing**
- One rate per night, total is the exact sum, money kept at 2 decimal places (`BigDecimal`).

### What is not covered

- **Restarts and multiple servers.** Data and locks are in memory, so nothing survives a restart
  and the locks only protect a single instance.
- **Concurrency over HTTP.** The concurrency tests call the service directly, not through a
  running server.
- **Front-desk double-booking.** `POST` and `PUT /api/bookings` are unchanged and do not run the
  overlap check. The tests confirm they still behave as before, not that they prevent clashes.
- **Seasonal pricing and load.** Only flat-rate pricing exists to test, and there are no load or
  performance tests.
