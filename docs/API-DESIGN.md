# API Design Note: Book-a-Cabin

**Status:** draft, ready for review before implementation
**Scope:** a retry-safe, conflict-aware way for guests to book a cabin, plus a booking history
that can always be reconstructed. The front-desk endpoints listed in the README stay exactly as
they are.

---

## 1. Resource model

| Resource | What it is | Identity |
| --- | --- | --- |
| **Cabin** | Existing. Has `sleeps` and a base `nightlyRate`. | `/api/cabins/{cabinId}` |
| **Booking** | Existing. One stay in one cabin for a half-open date range `[checkIn, checkOut)`. New bookings also store the **price agreed when they were made**. | `/api/bookings/{bookingId}` (same ID space the front desk already uses) |
| **Booking event** | New. An append-only record of something that happened to a booking (`CREATED`, `UPDATED`, `CANCELLED`) with a full snapshot of the booking at that moment. Never updated or deleted. | `/api/bookings/{bookingId}/history` |
| **Idempotency record** | New and internal (not exposed). Maps an `Idempotency-Key` to a fingerprint of the request and the response that was returned. | n/a |

Guest bookings and front-desk bookings are the **same resource**. A booking made through the
new endpoint appears in `GET /api/bookings` and can be read at the URI in its `Location` header.

## 2. Endpoints

| Verb | URI | Purpose | Success |
| --- | --- | --- | --- |
| `POST` | `/api/cabins/{cabinId}/bookings` | **Book a cabin** (guest flow; retry-safe and conflict-checked) | `201 Created` + `Location: /api/bookings/{id}` |
| `GET` | `/api/bookings/{bookingId}/history` | Full event history of a booking, oldest first. Still works after the booking is cancelled. | `200 OK` |
| `GET` | `/api/cabins/{cabinId}/availability?from=&to=` | *Proposed improvement:* booked ranges and a price quote for a date window, so a guest can check before booking | `200 OK` |

**Why a sub-resource for create:** the guest's choice is "this cabin, these dates", so the
cabin is in the path and the body holds only the stay details. Creating under the cabin while
the canonical URI stays `/api/bookings/{id}` keeps one booking ID space, so the front desk sees
guest bookings without any change on its side.

**Why not change `POST /api/bookings`:** the front desk relies on its current behaviour, and
the existing tests pin it down. Adding a required header or new 409s there could break that
client. The new endpoint is opt-in.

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
| `checkIn` | required, today or later |
| `checkOut` | required, after `checkIn` |
| `guests` | required, at least 1 and no more than the cabin's `sleeps` |
| `guestName`, `phone` | required, not blank |
| `Idempotency-Key` header | required, 8 to 64 characters (a UUID is recommended) |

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
             "total": 2700.00 },
  "createdAt": "2026-12-16T15:00:00Z" }
```

## 3. Status codes

| Code | When | Body |
| --- | --- | --- |
| **201 Created** | Booking created, **or** the original response replayed for a repeat of the same request (see section 4) | Booking + `Location` header |
| **200 OK** | `GET` history or availability | Resource |
| **400 Bad Request** | Bean Validation failure; `checkOut` not after `checkIn`; `guests` more than the cabin sleeps; `Idempotency-Key` missing or malformed; unreadable JSON or date | `ApiError` with `fields` filled per field |
| **404 Not Found** | Unknown `cabinId`; unknown `bookingId` on `/history` | `ApiError` |
| **409 Conflict** | Cabin already booked for overlapping dates | `ApiError` whose message names the clashing date range (no other guest's personal data) |
| **422 Unprocessable Content** | `Idempotency-Key` reused with a **different** request body or cabin | `ApiError` |

Every error uses the **existing `ApiError` shape**
(`timestamp, status, error, message, fields`), so clients parse one format.

**Overlap rule:** stays are half-open. A new stay `[in, out)` clashes with an existing booking
of the same cabin when `in < existing.checkOut && existing.checkIn < out`. So a 23 Dec
check-out and a 23 Dec check-in on the same cabin **do not** clash.

## 4. Same request sent twice

The client creates **one** `Idempotency-Key` per booking attempt and sends that same key on every
retry. The server fingerprints the request (SHA-256 over `cabinId` plus the body) and handles it
as follows:

| Situation | Behaviour |
| --- | --- |
| New key | Process normally. **If it succeeds**, store `key → (fingerprint, bookingId, response)`. |
| Same key, same fingerprint (a retry) | **No new booking.** Return the **stored original response**: `201`, same body, same `Location`, plus the header `Idempotent-Replayed: true`. |
| Same key, different fingerprint | `422`. The client reused a key for a different booking, which is a client bug, so we refuse it instead of guessing. |
| Two copies of the same request arrive **at the same time** | They are serialised on the key. The first creates the booking; the second waits, then gets the replay. |
| First attempt **failed** (400, 404 or 409) | Nothing is stored, because nothing was created. A retry is evaluated fresh against current state, so if the clashing booking has since been cancelled, the retry can succeed. |
| Request without the key | `400`. The endpoint never runs in an unsafe mode. |

**Why replay `201` rather than `200`:** a retry usually happens because the client never saw the
first response. Giving it the exact response it missed means client code needs no special
branch. `Idempotent-Replayed` lets a client or log tell the two apart if it cares.

**Why a client key and not dedupe on the booking details:** two different guests (or the same
guest on purpose) can send identical bodies, and the overlap check would turn a genuine retry
into a confusing `409`. A key states intent: *this is the same attempt*. It is the convention
used by Stripe and in the IETF `Idempotency-Key` draft, so clients already know it.

**Race safety:** the overlap check and the save run under a **per-cabin lock** in the service
layer, so two different requests for overlapping dates can never both pass the check. Exactly
one gets `201`; the other gets `409`.

## 5. History is never lost

- Every change writes a `BookingEvent` (event id, bookingId, type, timestamp, snapshot) to an
  append-only store: creates from **both** POST endpoints, `PUT /api/bookings/{id}`
  (`UPDATED`), and `DELETE /api/bookings/{id}` (`CANCELLED`).
- The existing endpoints keep their responses unchanged. They also write events, so a stay
  can be reconstructed even if the front desk changed or cancelled it.
- `GET /api/bookings/{id}` still returns `404` after a cancel (existing contract), but
  `GET /api/bookings/{id}/history` still returns every event. It returns `404` only for an ID
  that never existed.
- The price is captured **on the booking at creation** and in each snapshot, so a later rate
  change never rewrites what a guest agreed to pay.

## 6. Ready for seasonal pricing

- Pricing goes through a `PricingPolicy` interface: `quote(cabin, checkIn, checkOut)`
  returns a **per-night** breakdown and a total. Today's `FlatRatePricingPolicy` uses
  `cabin.nightlyRate` for every night.
- The response already lists each night with its own rate. When seasonal pricing ships, a
  `SeasonalPricingPolicy` replaces the flat one and nights start showing different rates.
  **No URI, status code, DTO or client change is needed.**
- Because the price is frozen at booking time, introducing seasons never changes the price
  of a stay that was already booked.

## 7. Layering

`CabinBookingController` (thin: reads the header, calls the service, builds the 201 and the
`Location` header) → `CabinBookingService` (validation beyond annotations, idempotency, locking,
overlap check, pricing, events) → `BookingRepository`, `BookingHistoryRepository`,
`IdempotencyRepository`. Constructor injection throughout. Entities are mapped to DTOs inside
the service and never reach the controller.

## 8. Known limits and questions for the reviewer

1. **Storage is in memory:** bookings, history and idempotency keys are lost on restart, and
   locks only work within one instance. Production would need a database, a unique index on the
   key, and an exclusion constraint or `SELECT … FOR UPDATE`.
2. **Idempotency keys never expire** in this build. In production they would be kept for at
   least 24 hours.
3. **`POST /api/bookings` (front desk) still has no overlap check.** It is left unchanged so as
   not to break the front desk. Should it adopt the same check later, once the front desk agrees?
4. **Currency:** I'm assuming GHS. Please confirm.
