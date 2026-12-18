# API Design Note: Book-a-Cabin
---

## 1. Resource model

| Resource | What it is | Identity |
| --- | --- | --- |
| **Cabin** | Existing. Has `sleeps` and a base `nightlyRate`. | `/api/cabins/{cabinId}` |
| **Booking** | Existing. One stay in one cabin for a half-open date range `[checkIn, checkOut)`. Bookings made through the new endpoint also store the **price agreed when they were made**. | `/api/bookings/{bookingId}` (same ID space the front desk already uses) |
| **Booking event** | New. An append-only record of something that happened to a booking, with a full snapshot of the booking at that moment. Never updated or deleted. | `/api/bookings/{bookingId}/history` |
| **Idempotency record** | New and internal (not exposed). Maps an `Idempotency-Key` to a fingerprint of the request and the booking it created. | n/a |

Guest bookings and front-desk bookings are the **same resource**. A booking made through the
new endpoint appears in `GET /api/bookings` and can be read at the URI in its `Location` header.

**Active vs cancelled:** the live booking store holds **active** bookings only.
`DELETE /api/bookings/{id}` removes the booking from the live store (a later `GET` returns 404,
as today) and appends a `CANCELLED` event to the history. Cancelled bookings therefore live only
in the history.

## 2. Endpoints

| Verb | URI | Purpose | Success |
| --- | --- | --- | --- |
| `POST` | `/api/cabins/{cabinId}/bookings` | **Book a cabin** (guest flow; retry-safe and conflict-checked) | `201 Created` + `Location: /api/bookings/{id}` |
| `GET` | `/api/bookings/{bookingId}/history` | Full event history of a booking, oldest first. Still works after the booking is cancelled. | `200 OK` |
| `GET` | `/api/cabins/{cabinId}/availability?from=&to=` | Booked ranges and a price quote for a date window (section 8) | `200 OK` |

**Why a sub-resource for create:** the guest's choice is "this cabin, these dates", so the
cabin is in the path and the body holds only the stay details. Creating under the cabin while
the canonical URI stays `/api/bookings/{id}` keeps one booking ID space, so the front desk sees
guest bookings without any change on its side.

**Front-desk endpoints are unchanged.** `POST /api/bookings` and `PUT /api/bookings/{id}` keep
their current behaviour and do not run the overlap check, because the front desk relies on them
as they are. They do record history events (section 7). The guest endpoint checks against
**all** active bookings, including front-desk ones.

### Request

```http
POST /api/cabins/2/bookings
Idempotency-Key: <client-generated-uuid>
Content-Type: application/json

{ "checkIn": "2027-02-10", "checkOut": "2027-02-13", "guests": 3,
  "guestName": "Ama Mensah", "phone": "0244000111" }
```

| Field | Rule (violations give 400 with field detail) |
| --- | --- |
| `checkIn` | required; today or later in **lodge time** (section 10) |
| `checkOut` | required; after `checkIn`; at most **90 nights** after `checkIn` (checked on the DTO and again in the service) |
| `guests` | required; at least 1 and no more than the cabin's `sleeps` |
| `guestName` | required; not blank; at most 100 characters |
| `phone` | required; not blank; at most 20 characters |
| `Idempotency-Key` header | required; 8 to 64 characters, only letters, digits and `-` (a UUID is recommended) |

### Response (201)

```http
HTTP/1.1 201 Created
Location: /api/bookings/3
```
```json
{ "id": 3, "cabinId": 2, "checkIn": "2027-02-10", "checkOut": "2027-02-13",
  "guests": 3, "guestName": "Ama Mensah", "phone": "0244000111",
  "price": { "currency": "GHS",
             "nights": [ {"date": "2027-02-10", "rate": 900.00},
                         {"date": "2027-02-11", "rate": 900.00},
                         {"date": "2027-02-12", "rate": 900.00} ],
             "total": 2700.00 } }
```

## 3. Status codes

| Code | When | Body |
| --- | --- | --- |
| **201 Created** | Booking created, **or** the original response replayed for a repeat of the same request (section 4) | Booking + `Location` header |
| **200 OK** | `GET` history or availability | Resource |
| **400 Bad Request** | Bean Validation failure (including name or phone too long, stay over 90 nights); `checkIn` in the past; `checkOut` not after `checkIn`; `guests` more than the cabin sleeps; `Idempotency-Key` missing or malformed; unreadable JSON or date; invalid availability window | `ApiError` with `fields` filled per field |
| **404 Not Found** | Unknown `cabinId`; unknown `bookingId` on `/history` | `ApiError` |
| **409 Conflict** | Cabin already has an **active** booking for overlapping dates | `ApiError` whose message names the clashing date range (no other guest's personal data) |
| **422 Unprocessable Content** | `Idempotency-Key` reused with a **different** request | `ApiError` |

Every error uses the **existing `ApiError` shape**
(`timestamp, status, error, message, fields`), so clients parse one format.

**Overlap rule:** stays are half-open. A new stay `[in, out)` clashes with an **active** booking
of the same cabin when `in < existing.checkOut && existing.checkIn < out`.
- A 23 Dec check-out and a 23 Dec check-in on the same cabin **do not** clash.
- Cancelled bookings are **never** considered, because the check reads only the live (active)
  store. Once a booking is cancelled, its dates can be booked again.

## 4. Same request sent twice (idempotency)

The client creates **one** `Idempotency-Key` per booking attempt and sends that same key on every
retry.

| Situation | Behaviour |
| --- | --- |
| New key | Process normally. **If it succeeds**, store `key → (fingerprint, booking)` in the same step as the booking (section 6). |
| Same key after it expires | Keys are remembered for **24 hours** (`lodge.idempotency-key-ttl`), then removed so the store cannot grow without bound. A request after that is treated as new. |
| Same key, same fingerprint (a retry) | **No new booking.** Return the original response: `201`, same body, same `Location`, plus the header `Idempotent-Replayed: true`. |
| Same key, different fingerprint | `422`. The client reused a key for a different booking, which is a client bug, so we refuse it instead of guessing. |
| Two copies of the same request arrive **at the same time** | Serialised by the **key lock** (section 5). The first creates the booking; the second waits, then gets the replay. |
| First attempt **failed** (400, 404 or 409) | Nothing is stored, because nothing was created. A retry is evaluated fresh against current state, so if the clashing booking has since been cancelled, the retry can succeed. |
| Request without the key | `400`. The endpoint never runs in an unsafe mode. |
| Replay after the booking was cancelled | Still the original `201` response, because the key records what happened to *that* request. The current state is at `GET /api/bookings/{id}/history`. |

### Fingerprint: normalised data, not raw JSON

The fingerprint is a SHA-256 hash over a **canonical string** built from the parsed request,
never from the raw JSON, so whitespace, field order and extra JSON fields do not change it.

```
cabinId | checkIn (ISO yyyy-MM-dd) | checkOut (ISO) | guests | trim(guestName) | phone with spaces and dashes removed
```

So the same data with fields reordered, extra whitespace or `" Ama Mensah "` gives the **same**
fingerprint and is treated as a retry. A different date, cabin or guest count gives a
**different** fingerprint, which means `422`.

**Why replay `201` rather than `200`:** a retry usually happens because the client never saw the
first response. Giving it the exact response it missed means client code needs no special
branch. `Idempotent-Replayed` lets a client or log tell the two apart if it cares.

**Why a client key and not dedupe on the booking details:** two different guests (or the same
guest on purpose) can send identical bodies, and the overlap check would turn a genuine retry
into a confusing `409`. A key states intent: *this is the same attempt*. It is the convention
used by Stripe and in the IETF `Idempotency-Key` draft, so clients already know it.

## 5. Concurrency: two separate locks

Two different problems need two different locks, both held in the **service layer**:

| Lock | Guards against | Scope |
| --- | --- | --- |
| **Key lock** (a fixed set of 256 locks, chosen by the key's hash) | The *same* request arriving twice at once and both creating a booking | Covers looking up the key, creating the booking and storing the key record |
| **Cabin lock** (one per `cabinId`) | *Different* requests for overlapping dates both passing the overlap check | Covers the overlap check and the save only |

**Order of operations for `POST /api/cabins/{cabinId}/bookings`:**

```
1. check Idempotency-Key is present and well-formed     no lock
2. compute fingerprint                                   no lock
3. acquire KEY lock
   4. key already stored?  same fingerprint -> replay | different -> 422
   5. validate dates and guests -> 400; cabin exists? -> else 404
   6. price the stay with PricingPolicy                  (pure calculation)
   7. acquire CABIN lock
      8. overlap with any active booking? -> 409
      9. commit booking + CREATED event + idempotency record   (section 6)
   10. release CABIN lock
11. release KEY lock
```

- The replay check (step 4) comes before date validation, so a retry still gets its original
  response even if it arrives after the check-in date has passed.
- **Deadlock-free:** locks are always taken in the same order, key then cabin, and never the
  other way round.
- **Short cabin lock:** guests booking different cabins never wait for each other, and pricing
  happens before the cabin lock is taken.

## 6. Data consistency: one atomic commit

A booking, its `CREATED` event and its idempotency record must exist **all together or not at
all**. Otherwise a retry could create a duplicate (booking saved, key not saved), or history
could miss a booking.

- **Check first, write last:** everything that can fail (key, validation, cabin lookup,
  pricing, overlap) happens **before** the first write.
- **One commit step:** a single `commit(...)` method in the service writes the three stores
  together: booking, then event, then idempotency record. It runs while both locks are held,
  so no other booking request can see or act on a half-written state.

## 7. History is never lost

- Every change writes a `BookingEvent`
  (`eventId, bookingId, type, source, occurredAt, snapshot`) to an append-only store.

  | type | written by |
  | --- | --- |
  | `CREATED` | `POST /api/cabins/{id}/bookings` (`source: GUEST_API`) and `POST /api/bookings` (`source: FRONT_DESK`) |
  | `UPDATED` | `PUT /api/bookings/{id}` (`FRONT_DESK`) |
  | `CANCELLED` | `DELETE /api/bookings/{id}` (`FRONT_DESK`) |
  | `IMPORTED` | at startup, for bookings that existed before history began (`SYSTEM`) |

- **Existing bookings:** the seed bookings were made before history existed, so we never saw
  them being created. At startup, each booking already in the store gets one `IMPORTED` event
  with a snapshot of the booking. We use `IMPORTED` rather than a made-up `CREATED`, because
  history must never claim something we didn't see. Their `price` is `null` (not recorded).
- Front-desk bookings also have `price: null`, because the front-desk endpoint does not price
  stays. A front-desk `PUT` keeps the agreed price only if the cabin and dates are unchanged;
  otherwise the live booking's price becomes `null`, and the original agreed price stays in the
  history.
- The existing endpoints keep their responses unchanged; they only write events as well.
- `GET /api/bookings/{id}` still returns `404` after a cancel, but
  `GET /api/bookings/{id}/history` returns every event. It returns `404` only for an ID that
  never existed.

## 8. Availability check

```http
GET /api/cabins/2/availability?from=2027-02-10&to=2027-02-13
```
```json
{ "cabinId": 2, "from": "2027-02-10", "to": "2027-02-13",
  "available": false,
  "bookedRanges": [ { "checkIn": "2027-02-12", "checkOut": "2027-02-15" } ],
  "quote": null }
```
When `available` is `true`, `bookedRanges` is empty and `quote` holds the same `price` object a
booking would contain.

| Rule | Error |
| --- | --- |
| `from` and `to` required, ISO `yyyy-MM-dd` | 400 with field detail |
| `to` after `from` | 400 (`fields.to`) |
| `from` today or later (lodge time) | 400 (`fields.from`) |
| window at most **90 nights** | 400 (`fields.to`) |
| unknown `cabinId` | 404 |

- `bookedRanges` contains **dates only**, never guest names or phone numbers.
- **It is a snapshot, not a hold.** `available: true` does **not** reserve the cabin or
  guarantee the booking. Another guest can book in between, and the `POST` can still return
  `409`. Only the `POST` is authoritative. The response is sent with `Cache-Control: no-store`
  so no cache serves stale availability.

## 9. Pricing and money

- Pricing goes through a `PricingPolicy` interface (the Strategy pattern):
  `PriceQuote quote(Cabin cabin, LocalDate checkIn, LocalDate checkOut)`, which returns a
  **per-night** breakdown and a total. Today's `FlatRatePricingPolicy` uses
  `cabin.nightlyRate` for every night.
- **Money is always `java.math.BigDecimal`**, never `double` or `float`. Rates and totals use
  scale 2 with `RoundingMode.HALF_UP`, and the total is the exact sum of the nightly rates.
  Currency is a field on the quote, set by `lodge.currency` (`GHS`).
- When seasonal pricing ships, a `SeasonalPricingPolicy` replaces the flat one and nights start
  showing different rates. **No URI, status code, DTO or client change is needed.**
- Because the price is frozen at booking time, introducing seasons never changes the price of a
  stay that was already booked.

## 10. Time zone and "today"

- The lodge is in Ghana, so **"today" means the current date in `Africa/Accra`** (UTC+0, no
  daylight saving). The server machine's default time zone is never used.
- A single `java.time.Clock` bean, using the zone in `lodge.time-zone` (`Africa/Accra`), is injected wherever "today" is needed.
  The "not in the past" checks for `checkIn` and the availability `from` are done in the service
  with `LocalDate.now(clock)`, not with `@FutureOrPresent`, which would use the JVM's default
  zone. Tests use a fixed `Clock`, so date-based tests are deterministic.
- Stay dates (`checkIn`, `checkOut`) are plain `LocalDate`s with no time and no zone. History
  timestamps (`occurredAt`) are `Instant`s in **UTC** (ISO-8601 with `Z`).
