# High-Concurrency Flash-Sale & Event Ticketing Engine

A full-stack, concurrency-safe event ticketing platform built with **Spring Boot 3**, **MySQL 8**, **Redis**, and **React (Vite + Tailwind CSS)**. Designed to prevent double-bookings, race conditions, and duplicate payment/checkout submissions during high-traffic flash-sale ticket drops.

---

## Architecture Diagram

```text
+-----------------------------------------------------------------------------+
|                        React + Vite + Tailwind Frontend                      |
|   Login/Demo Auth  |  Events Lobby  |  Live Seat Grid (3s Poll) | Bookings  |
+--------------------------------------+--------------------------------------+
                                       |  HTTP / REST + Bearer JWT
                                       |  + Idempotency-Key (UUID v4)
                                       v
+-----------------------------------------------------------------------------+
|                        Spring Boot 3 Backend (Java 17+)                      |
|                                                                             |
|  [JwtAuthenticationFilter] ---> [Role-Based Security: USER / ADMIN]         |
|          |                                                                  |
|          +---> POST /api/seats/{seatId}/lock                                |
|          |       `--> Redis SETNX seat_lock:{seatId} = userId (600s TTL)    |
|          |                                                                  |
|          +---> POST /api/bookings/checkout (Header: Idempotency-Key)        |
|          |       1. Check BookingRepository.findByIdempotencyKey(...)       |
|          |       2. Verify caller owns Redis lock seat_lock:{seatId}        |
|          |       3. @Transactional MySQL commit:                            |
|          |            - Seat.status = BOOKED (@Version Optimistic Lock)     |
|          |            - Insert Booking (UK: idempotency_key,                |
|          |                              UK: event_id + seat_number)         |
|          |       4. Atomic Lua DEL seat_lock:{seatId} if owned by caller    |
|          |                                                                  |
|          +---> DELETE /api/seats/{seatId}/lock (Atomic Lua ownership DEL)   |
+-------------------+-----------------------------------+---------------------+
                    |                                   |
                    v                                   v
      +---------------------------+       +-----------------------------------+
      |       Redis 7 Cache       |       |            MySQL 8 DB               |
      |  Key: seat_lock:{seatId}  |       |  users | events | seats | bookings  |
      |  Val: userId | TTL: 600s  |       |  @Version + Unique Constraints    |
      +---------------------------+       +-----------------------------------+
```

---

## Concurrency & Correctness Guarantees

This engine uses **three defense-in-depth layers** so that even if 1,000+ users click the same seat at the exact same millisecond, **at most one booking succeeds**:

1. **Distributed Seat Locking (`Redis SETNX` + 600s TTL):**
   - `POST /api/seats/{seatId}/lock` executes Redis `setIfAbsent("seat_lock:" + seatId, userId, Duration.ofSeconds(600))`.
   - Only one caller atomically wins the lock; all competing callers receive HTTP `409 Conflict`.
   - If the lock holder abandons checkout, Redis automatically expires the key after 10 minutes (600s), returning the seat to `AVAILABLE` with zero background sweepers.
   - Releasing a lock (`DELETE /api/seats/{seatId}/lock` or post-checkout cleanup) runs an atomic Redis Lua script that deletes the key **only if** its value still matches the caller's `userId`.

2. **MySQL Optimistic Locking (`@Version`) & Unique Constraints:**
   - Inside `BookingTransactionService.confirmBookingInTransaction` (`@Transactional`), `Seat` is updated to `BOOKED` and flushed with JPA `@Version` optimistic locking.
   - `bookings` enforces database-level unique constraints on both `idempotency_key` and `(event_id, seat_number)`. Any concurrent write conflict throws `ObjectOptimisticLockingFailureException` or `DataIntegrityViolationException`, mapped cleanly to HTTP `409 Conflict`.

3. **Idempotent Checkout (`Idempotency-Key` Header):**
   - The frontend attaches a per-attempt UUID v4 `Idempotency-Key` header to `POST /api/bookings/checkout`.
   - Retrying the same request on a flaky mobile network returns the existing `CONFIRMED` booking without creating duplicate database rows or double-charging.

---

## Repository Structure

```text
EventTicketingEngine/
├── docker-compose.yml              # MySQL 8 + Redis 7 local infrastructure
├── .gitignore
├── README.md
├── backend/                        # Spring Boot 3 (Maven, Java 17+)
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/ticketing/engine/
│       │   ├── config/             # SecurityConfig, DataSeeder
│       │   ├── controller/         # Auth, Events, Admin, SeatLock, Bookings
│       │   ├── dto/                # Java 17 request/response records
│       │   ├── exception/          # GlobalExceptionHandler & custom exceptions
│       │   ├── model/              # User, Event, Seat (@Version), Booking
│       │   ├── repository/         # Spring Data JPA repositories
│       │   ├── security/           # JWT service, filter, UserPrincipal
│       │   └── service/            # Redis/InMemory lock providers & services
│       ├── main/resources/
│       │   ├── application.properties
│       │   └── application-local.properties
│       └── test/java/com/ticketing/engine/
│           └── SeatBookingConcurrencyTest.java
└── frontend/                       # React 18 + Vite + Tailwind CSS
    ├── package.json
    ├── vite.config.js
    └── src/
        ├── api/client.js           # Axios client with JWT + Idempotency-Key
        ├── components/             # Navbar, AdminEventModal
        ├── context/                # AuthContext
        └── pages/                  # Login/Register, Events Lobby, Seat Map, My Bookings
```

---

## Getting Started

### Prerequisites
- **Java 17+** and **Maven 3.9+**
- **Node.js 18+** and **npm**
- **Docker & Docker Compose** (optional — see the Windows Local Fallback option below)

### Option A: Full Stack with Docker (MySQL 8 + Redis 7)

1. **Start MySQL 8 and Redis:**
   ```bash
   docker compose up -d
   ```

2. **Run the Spring Boot Backend:**
   ```bash
   cd backend
   mvn spring-boot:run
   ```
   The API starts on `http://localhost:8080`.

3. **Run the React Frontend:**
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
   Open `http://localhost:5173`.

### Option B: Windows Local Fallback Profile (No Docker Required)

If you want to run immediately on Windows without Docker, MySQL, or Redis installed, activate the `local` Spring profile (`H2` in MySQL compatibility mode + thread-safe in-memory `SETNX` TTL lock store):

```powershell
cd backend
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```

Then start the frontend in another terminal:
```powershell
cd frontend
npm install
npm run dev
```

---

## Demo Credentials & Seeded Data

`DataSeeder` populates the following on startup:

| Role | Email | Password |
| :--- | :--- | :--- |
| **User** (`ROLE_USER`) | `user@ticketing.com` | `user123` |
| **Admin** (`ROLE_ADMIN`) | `admin@ticketing.com` | `admin123` |

Two sample flash-sale events (**40 seats each**, rows `A1–A10` through `D1–D10`) are seeded automatically. The Login page also includes one-click **Fill Demo User** and **Fill Demo Admin** buttons.

---

## Running Verification & Concurrency Tests

### Backend Tests (20-Thread Concurrency + Idempotency + Lock Release)
```bash
cd backend
mvn test
```
`SeatBookingConcurrencyTest` spawns **20 parallel threads** synchronized via `CountDownLatch` competing to lock and book the exact same seat simultaneously, asserting that **only 1 thread succeeds**, 19 receive `ConflictException`, and `bookings` contains exactly 1 confirmed row.

### Frontend Production Build
```bash
cd frontend
npm run build
```

---

## API Documentation

### Authentication
| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/auth/register` | Public | Register a new `ROLE_USER` account and receive a JWT |
| `POST` | `/api/auth/login` | Public | Authenticate with email/password and receive a JWT |

### Events & Seats
| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/events` | Public | List all events with live `availableSeats`, `lockedSeats`, `bookedSeats` |
| `GET` | `/api/events/{eventId}/seats` | Public (enhanced if JWT) | Get live seat map (`AVAILABLE`, `LOCKED` + `lockRemainingSeconds`, `BOOKED`) |
| `POST` | `/api/admin/events` | `ROLE_ADMIN` | Create a new flash-sale event and auto-generate its seat grid |

### Distributed Seat Locking & Checkout
| Method | Endpoint | Auth | Headers / Body | Description |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/seats/{seatId}/lock` | Authenticated | — | Acquire 600s Redis `SETNX` lock (`409 Conflict` if locked/booked) |
| `DELETE` | `/api/seats/{seatId}/lock` | Authenticated | — | Manually release caller's Redis seat lock |
| `POST` | `/api/bookings/checkout` | Authenticated | Header: `Idempotency-Key: <uuid>`<br>Body: `{ "seatId": 1 }` | Verify Redis lock, commit `@Transactional` booking, delete lock |
| `GET` | `/api/bookings/my` | Authenticated | — | List confirmed bookings for the authenticated user |
