# Clinic Management API

A production-ready RESTful backend for managing doctors, patients, and appointments in a clinic, built with **Java 17**, **Spring Boot 4.1.1**, **Spring Security (OAuth2 Resource Server / HS256 JWT)**, **Spring Data JPA**, **Flyway**, and **MySQL**.

---

## Features

- **JWT Authentication & RBAC**: Stateless HS256 JWT authentication with `ADMIN`, `DOCTOR`, and `PATIENT` roles, `@PreAuthorize` method security, and service-layer ownership enforcement.
- **Account Management**: Public patient self-registration, admin-seeded startup account, admin-provisioned doctor accounts, and authenticated password changes.
- **Doctor Management**: Paginated listing, combined `name` + `specialization` search, daily slot availability lookup, and doctor-patient appointment history.
- **Patient Management**: Paginated listing and search (scoped to appointed patients for `DOCTOR`), plus self-service `/me` profile endpoints for `PATIENT`.
- **Appointment Scheduling Engine**:
  - Fixed-length time slots (default 30 min) within configurable working hours (`09:00`–`17:00`).
  - Past-date/time rejection and configurable booking horizon (`max-days-ahead`, default 90).
  - Double-booking prevention for both doctors and patients (enforced in service logic and via DB unique constraint on active `BOOKED` slots).
  - State machine: `BOOKED -> CANCELLED | COMPLETED` (terminal states; `COMPLETED` disallowed before the appointment date; rescheduling allowed only while `BOOKED`).
  - Multi-filter search (`doctorId`, `patientId`, `status`, `fromDate`, `toDate`) respecting role ownership.
- **Consistent JSON Error Handling**: Unified `ApiErrorResponse` across controllers and security entry points.
- **API Documentation & Observability**: OpenAPI / Swagger UI (enabled in `dev` profile) and Spring Boot Actuator (`/actuator/health`, `/actuator/info`).
- **Database Migrations & Containerization**: Flyway migrations (`V1__baseline.sql`), multi-stage `Dockerfile`, `docker-compose.yml`, and GitHub Actions CI.

---

## Tech Stack

- **Language**: Java 17
- **Framework**: Spring Boot 4.1.1 (WebMVC, Data JPA, Validation, Security, OAuth2 Resource Server, Actuator)
- **Database**: MySQL 8 (H2 in MySQL mode for automated tests)
- **Migrations**: Flyway (`flyway-mysql`)
- **Documentation**: `springdoc-openapi-starter-webmvc-ui` 3.0.3
- **Build & Test**: Maven Wrapper (`./mvnw`), JUnit 5, Mockito, MockMvc

---

## Architecture

Layered architecture (`controller -> service -> repo -> DB`) with DTOs and mappers:

```text
src/main/java/com/example/clinic2
├── config          # @ConfigurationProperties, CORS, OpenAPI, AdminDataSeeder
├── controller      # REST controllers (/api/v1/**)
├── dto             # Request/response DTOs with Jakarta Bean Validation
├── entity          # JPA entities & enums
├── exception       # Domain exceptions, ApiErrorResponse, GlobalExceptionHandler
├── mapper          # Entity <-> DTO mappers
├── repo            # Spring Data JPA repositories + Specifications + @EntityGraph
├── security        # SecurityConfig, HS256 JwtKeyConfig, JwtService, JSON 401/403 handlers
└── service         # Transactional business logic, scheduling rules, ownership checks
```

---

## Environment Variables

Copy `.env.example` to `.env` and configure:

| Variable | Description | Default / Example |
|---|---|---|
| `DB_URL` | JDBC URL for MySQL | `jdbc:mysql://localhost:3306/clinic_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` |
| `DB_USERNAME` | Database username | `root` |
| `DB_PASSWORD` | Database password | `changeme` |
| `JWT_SECRET` | HS256 signing secret (min 32 bytes) | *(required, never commit)* |
| `JWT_EXPIRATION_MINUTES` | JWT token lifetime in minutes | `60` |
| `ADMIN_USERNAME` | Startup seeded `ADMIN` username (skipped if blank) | `admin` |
| `ADMIN_PASSWORD` | Startup seeded `ADMIN` password (skipped if blank) | `ChangeMe123!` |
| `CORS_ALLOWED_ORIGINS` | Comma-separated allowed CORS origins | `http://localhost:3000,http://localhost:5173` |

---

## Running Locally

### Option 1: Maven (with local MySQL)

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

When running with the `dev` profile, Swagger UI is available at:
- `http://localhost:8080/swagger-ui.html`
- `http://localhost:8080/v3/api-docs`

### Option 2: Docker Compose (MySQL + API)

```bash
cp .env.example .env
# Edit .env with your secrets
docker compose up --build
```

Health check:
- `GET http://localhost:8080/actuator/health`

---

## Authentication Flow

1. **Register** a patient account via `POST /api/v1/auth/register` (always creates `ROLE_PATIENT`).
2. **Login** via `POST /api/v1/auth/login` to receive a JSON response:
   ```json
   {
     "token": "<jwt>",
     "tokenType": "Bearer",
     "expiresInSeconds": 3600,
     "role": "ROLE_PATIENT"
   }
   ```
3. Pass `Authorization: Bearer <jwt>` on protected requests.
4. **Doctors** are created by an `ADMIN` via `POST /api/v1/doctors` (which provisions both the `Doctor` profile and a `ROLE_DOCTOR` user account).

---

## Permission Matrix

| Endpoint | ADMIN | DOCTOR | PATIENT | Public |
|---|---|---|---|---|
| `POST /api/v1/auth/login`, `/register` | - | - | - | Yes |
| `POST /api/v1/auth/change-password` | Yes | Yes | Yes | No |
| `GET /api/v1/doctors`, `/{id}`, `/search`, `/{id}/availability` | Yes | Yes | Yes | No |
| `POST /api/v1/doctors`, `DELETE /api/v1/doctors/{id}` | Yes | No | No | No |
| `PUT /api/v1/doctors/{id}` | Yes | Own only | No | No |
| `GET /api/v1/doctors/{id}/patients` | Yes | Own only | No | No |
| `GET /api/v1/doctors/me`, `/me/appointments` | - | Yes | - | No |
| `GET /api/v1/patients`, `/search` | Yes | Appointed only | No | No |
| `GET /api/v1/patients/{id}` | Yes | Appointed only | Own only | No |
| `POST /api/v1/patients`, `DELETE /api/v1/patients/{id}` | Yes | No | No | No |
| `PUT /api/v1/patients/{id}` | Yes | No | Own only | No |
| `GET /api/v1/patients/me`, `PUT /api/v1/patients/me` | - | - | Yes | No |
| `GET /api/v1/appointments` | All | Own only | No | No |
| `GET /api/v1/appointments/search` | All | Own only | Own only | No |
| `GET /api/v1/appointments/me` | - | Own only | Own only | No |
| `GET /api/v1/appointments/{id}` | Yes | Own only | Own only | No |
| `POST /api/v1/appointments` | Any patient | No | Self only | No |
| `PATCH /api/v1/appointments/{id}/reschedule` | Yes | Own only | Own only (`BOOKED`) | No |
| `PATCH /api/v1/appointments/{id}/status` | Yes | Own (`CANCELLED`/`COMPLETED`) | Own (`CANCELLED`) | No |
| `PATCH /api/v1/appointments/{id}/cancel` | Yes | Own only | Own only | No |
| `PATCH /api/v1/appointments/{id}/complete` | Yes | Own only | No | No |
| `DELETE /api/v1/appointments/{id}` | Yes | No | No | No |

Accessing another user's resource returns **403 Forbidden**; missing resources return **404 Not Found**.

---

## API Examples

### Register Patient

**POST** `/api/v1/auth/register`

```json
{
  "username": "john.doe",
  "password": "Password123!",
  "name": "John Doe",
  "age": 30,
  "phone": "+94771234567"
}
```
Response: `201 Created`

### Create Doctor (ADMIN)

**POST** `/api/v1/doctors`

```json
{
  "name": "Dr. Kamal Perera",
  "specialization": "Cardiology",
  "username": "dr.kamal",
  "password": "Password123!"
}
```
Response: `201 Created` with `Location: /api/v1/doctors/1`

### Check Doctor Availability

**GET** `/api/v1/doctors/1/availability?date=2026-12-01`

### Book Appointment

**POST** `/api/v1/appointments`

```json
{
  "doctorId": 1,
  "date": "2026-12-01",
  "time": "10:30:00",
  "reason": "Regular medical checkup"
}
```
*(Note: `patientId` is required when booked by `ADMIN`; for `PATIENT` it is derived from the authenticated user.)*

### Reschedule Appointment

**PATCH** `/api/v1/appointments/{id}/reschedule`

```json
{
  "date": "2026-12-02",
  "time": "11:00:00"
}
```
Response: `204 No Content`

### Search Doctors & Appointments

```text
GET /api/v1/doctors/search?name=Kamal&specialization=Cardiology&page=0&size=10&sort=name,asc
GET /api/v1/appointments/search?doctorId=1&status=BOOKED&fromDate=2026-12-01&toDate=2026-12-31
```

---

## Scheduling Rules

- Appointments cannot be booked or rescheduled into the past.
- Slots must fall within working hours (`app.scheduling.start-time=09:00` to `end-time=17:00`) and align to `app.scheduling.slot-minutes=30`.
- Bookings cannot exceed `app.scheduling.max-days-ahead=90` days in advance.
- Doctors and patients cannot have overlapping `BOOKED` appointments at the same date and time (`409 Conflict`).
- Status transitions: `BOOKED -> CANCELLED` or `BOOKED -> COMPLETED` only. `CANCELLED` and `COMPLETED` are terminal. `COMPLETED` cannot be set before the appointment date.

---

## Error Response Format

All API and security errors return a consistent JSON structure:

```json
{
  "timestamp": "2026-12-01T10:15:30Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/v1/auth/register",
  "fieldErrors": [
    {
      "field": "phone",
      "message": "Phone must be E.164 (+94771234567) or local (0771234567)."
    }
  ]
}
```

---

## Testing

Automated tests use H2 in MySQL compatibility mode (no local MySQL required):

```bash
./mvnw clean verify
```

---

## Project Status

Backend complete: secured, validated, documented, containerized, and covered by unit, web, repository, and end-to-end integration tests.
