# Clinic Management API — QA Test Report

## 1. Summary

| Metric | Value |
|---|---|
| **Target Commit** | `09b21aa` (`main`, zero changes under `src/main`) |
| **Total Tests** | 61 |
| **Passed** | 60 |
| **Failed** | 1 (tagged `@Tag("known-bug")`) |
| **Skipped** | 0 |
| **Execution Time** | ~67 s (`./mvnw clean test`) |
| **JaCoCo Coverage** | **68.3%** instructions (2,167 / 3,175), **72.4%** lines (548 / 757) |

---

## 2. Bug Report Table

### Newly Discovered Bug

| ID | Severity | Area | Title | Steps to Reproduce | Expected vs Actual | Failing Test | Suggested Fix |
|---|---|---|---|---|---|---|---|
| BUG-NEW-1 | Medium | Validation (`PatientCreateDto` / `RegisterRequest`) | International phone numbers without `+` (e.g. `94771234567`) are rejected | `POST /api/v1/patients` with `"phone": "94771234567"` | **Expected**: `201 Created` for valid international/12-digit numbers without `+`. **Actual**: `400 Bad Request` because regex `^(\+\d{7,15}\|0\d{9})$` requires a leading `+` or `0`. | `ValidationAndEdgeCaseTest#phoneEdgeCase_countryCodeWithoutPlus_shouldBeAccepted` | Relax `@Pattern` to `^(\+?\d{7,15}\|0\d{9})$` on `PatientCreateDto.phone` and `RegisterRequest.phone`. |

### Verification of All 15 Suspected Bugs

| # | Suspected Bug | Status | Evidence / Test |
|---|---|---|---|
| 1 | `PATCH /appointments/{id}/reschedule` always fails (`@NotBlank` on `LocalDate`) | **NOT REPRODUCED** (fixed in `09b21aa`) | `AppointmentControllerWebTest#rescheduleAppointment_asPatient_returns204`, `ClinicFlowIntegrationTest` |
| 2 | `MethodArgumentNotValidException` returns HTTP 200 with first message | **NOT REPRODUCED** (fixed in `09b21aa`) | `AuthControllerWebTest#register_invalidPayload_returns400WithFieldErrors` (returns `400` + `fieldErrors` array) |
| 3 | `RuntimeException` maps everything to 404 | **NOT REPRODUCED** (fixed in `09b21aa`) | `AuthControllerWebTest#login_badCredentials_returns401Json`, `ValidationAndEdgeCaseTest`, `BusinessLogicAndNPlusOneTest` |
| 4 | Ephemeral JWT keys break tokens on restart | **NOT REPRODUCED** (fixed in `09b21aa`) | `SecurityAndAuthorizationTest#restartSimulation_tokenSurvivesNewDecoderWithSameSecret` |
| 5 | Missing authorization on most endpoints | **NOT REPRODUCED** (fixed in `09b21aa`) | `SecurityAndAuthorizationTest#patientPermissions_enforcedStrictly`, `#doctorOwnership_enforcedForUpdateAndPatients` |
| 6 | Patient can book for another patient | **NOT REPRODUCED** (fixed in `09b21aa`) | `SecurityAndAuthorizationTest#patientPermissions_enforcedStrictly`, `AppointmentServiceTest#createAppointment_asPatientForOtherPatient_throwsAccessDenied` |
| 7 | `phone` stored as `int` (overflow / lost leading zero) | **PARTIAL** (`0771234567` & `+94771234567` work; `94771234567` without `+` rejected) | `ValidationAndEdgeCaseTest#phoneEdgeCases_localAndE164AcceptedAndPreserved`, `#phoneEdgeCase_countryCodeWithoutPlus_shouldBeAccepted` |
| 8 | `@NotNull` on primitives/strings accepts `0`, negatives, empty strings | **NOT REPRODUCED** (fixed in `09b21aa`; `0` is valid per `@Min(0)`, negatives rejected) | `AuthControllerWebTest#register_invalidPayload_returns400WithFieldErrors` |
| 9 | Doctor search ignores `specialization` when `name` is provided | **NOT REPRODUCED** (fixed in `09b21aa`) | `ValidationAndEdgeCaseTest#doctorSearch_withBothNameAndSpecialization_filtersByBoth`, `RepositoryTest#doctorSpecification_combinesNameAndSpecialization` |
| 10 | Deleting doctor/patient with appointments causes FK error masked as 404 | **NOT REPRODUCED** (fixed in `09b21aa`) | `BusinessLogicAndNPlusOneTest#invalidStateTransitionsAndDeleteWithAppointments_return409` |
| 11 | Create endpoints return 200 instead of 201 | **NOT REPRODUCED** (fixed in `09b21aa`; returns `201` with `Location`, delete returns `204`) | `DoctorControllerWebTest#createDoctor_asAdmin_returns201WithLocation`, `PatientControllerWebTest#addPatient_asAdmin_returns201`, `AppointmentControllerWebTest#createAppointment_asPatient_returns201` |
| 12 | No time field, no double-booking protection, no status state machine | **NOT REPRODUCED** (fixed in `09b21aa`) | `AppointmentServiceTest`, `BusinessLogicAndNPlusOneTest`, `ClinicFlowIntegrationTest` (5 concurrent bookings: 1 x `201`, 4 x `409`) |
| 13 | `AuthController` lacks `@Valid` | **NOT REPRODUCED** (fixed in `09b21aa`) | `AuthControllerWebTest#register_invalidPayload_returns400WithFieldErrors` |
| 14 | `/api/v1/doctors/{id}/patients` readable by any authenticated user | **NOT REPRODUCED** (fixed in `09b21aa`) | `SecurityAndAuthorizationTest#patientPermissions_enforcedStrictly`, `#doctorOwnership_enforcedForUpdateAndPatients` |
| 15 | `GET /doctors` and `GET /patients` not paginated | **NOT REPRODUCED** (fixed in `09b21aa`) | `DoctorController`, `PatientController`, `ValidationAndEdgeCaseTest` |

---

## 3. Passed Checks

- **Unit Tests (`AppointmentServiceTest`, `DoctorServiceTest`, `PatientServiceTest`, `AuthServiceTest`, `MapperTest`, `JwtServiceTest`)**: All service business rules, slot validation, state transitions, ownership checks, mappers, and HS256 JWT claims/TTL verified.
- **Repository Tests (`RepositoryTest`)**: H2 MySQL-mode queries, case-insensitive paging/sorting, `findPatientsByDoctorId` distinctness, `UserRepository` unique username constraint, and DB-level `active_slot_key` double-booking constraint verified.
- **Web Layer (`@WebMvcTest`)**: Auth, Doctor, Patient, and Appointment controllers verified for `200`/`201`/`204`/`400`/`401`/`403` and `Location` headers.
- **Security & Authorization (`SecurityAndAuthorizationTest`)**: Full RBAC matrix, expired/tampered/wrong-key/missing-`Bearer` JWT rejection (`401`), restart key survival, and BCrypt password hashing verified.
- **N+1 Query Check (`BusinessLogicAndNPlusOneTest`)**: Listing 25 appointments executed `<= 4` SQL statements via `@EntityGraph`.
- **Concurrency (`ClinicFlowIntegrationTest`)**: 5 simultaneous bookings for the same doctor/slot yielded exactly 1 `201 Created` and 4 `409 Conflict`.

---

## 4. Test Corrections

- Upgraded `jacoco-maven-plugin` from `0.8.12` to `0.8.14` in `pom.xml` because the local JDK (Java 25, class file major version 69) was unsupported by JaCoCo `0.8.12`.

---

## 5. Untestable or Risky Areas

- **Live MySQL 8 & Flyway Execution**: All tests ran against H2 in `MODE=MySQL` with Flyway disabled in `application-test.properties`. `V1__baseline.sql` and `docker-compose.yml` were not executed against a live MySQL 8 instance in this environment.

---

## 6. How to Run

- **Run all tests (including known-bug tests):**
  ```bash
  ./mvnw clean test
  ```
- **Run only known-bug tests:**
  ```bash
  ./mvnw test -Dgroups=known-bug
  ```
- **Run excluding known-bug tests (green regression suite):**
  ```bash
  ./mvnw test -DexcludedGroups=known-bug
  ```
