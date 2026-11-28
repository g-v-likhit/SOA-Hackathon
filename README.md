# HealthConnect

HealthConnect is a telemedicine and virtual consultation platform implemented as a Java 21, Spring Boot, and Spring Cloud Maven multi-module application with a React/Vite frontend.

The project demonstrates independent service registration, patient and practitioner CRUD, appointment and prescription services, PostgreSQL persistence, user registration, BCrypt password hashing, and signed JWT login/verification. It is an initial implementation, not a complete production telemedicine platform.

## Project objectives

- Separate authentication, patient, practitioner, appointment, and prescription responsibilities into independently runnable services.
- Demonstrate a Eureka service registry and PostgreSQL persistence for each domain service.
- Provide REST CRUD operations for patient, practitioner, appointment, and prescription records.
- Demonstrate registration, password hashing, login, signed JWT issuance, and verification.
- Use service discovery for API-based cross-service reference validation without sharing databases or JPA entities.

## Architecture

```mermaid
flowchart LR
    Client[Frontend / Postman]
    Eureka[Eureka Server<br/>8761]
    Gateway[API Gateway<br/>8080]
    Auth[Auth Service<br/>8086]
    Patient[Patient Service<br/>8082]
    Practitioner[Practitioner Service<br/>8083]
    Appointment[Appointment Service<br/>8084]
    Prescription[Prescription Service<br/>8085]
    AuthDB[(healthconnect_auth)]
    PatientDB[(healthconnect_patient)]
    PractitionerDB[(healthconnect_practitioner)]
    AppointmentDB[(healthconnect_appointment)]
    PrescriptionDB[(healthconnect_prescription)]

    Client --> Gateway
    Client --> Auth
    Gateway --> Auth
    Gateway --> Patient
    Gateway --> Practitioner
    Gateway --> Appointment
    Gateway --> Prescription
    Auth -. register / discover .-> Eureka
    Patient -. register / discover .-> Eureka
    Practitioner -. register / discover .-> Eureka
    Appointment -. register / discover .-> Eureka
    Prescription -. register / discover .-> Eureka
    Appointment -->|Load-balanced API lookup| Patient
    Appointment -->|Load-balanced API lookup| Practitioner
    Prescription -->|Load-balanced API lookup| Appointment
    Auth --> AuthDB
    Patient --> PatientDB
    Practitioner --> PractitionerDB
    Appointment --> AppointmentDB
    Prescription --> PrescriptionDB
```

Each data-owning service has an independent PostgreSQL database. Appointment and prescription records keep foreign-service identifiers only; references are validated through Eureka-discovered APIs. The API Gateway validates JWTs and routes requests to logical Eureka service names.

## Technology stack

- Java 21
- Maven multi-module project
- Existing React 18 / Vite frontend (`frontend/`)
- Spring Boot 3.4.4
- Spring Cloud 2024.0.1
- Spring Web / REST
- Spring Boot Actuator health endpoints
- Spring Data JPA and Hibernate
- Spring Security and BCrypt password encoding
- JJWT 0.12.6, HMAC-SHA256 signed JWTs
- PostgreSQL
- Spring Cloud Netflix Eureka Server and Eureka Client

## Modules and configured ports

| Maven module | Eureka application name | Configured port | PostgreSQL database | Purpose |
|---|---|---:|---|---|
| `eureka-server` | — | 8761 | — | Service registry and dashboard |
| `api-gateway` | `API-GATEWAY` | 8080 | — | JWT validation and discovery-based routing |
| `auth-service` | `AUTH-SERVICE` | 8086 | `healthconnect_auth` | Registration, login, JWT issuance and verification |
| `patient-service` | `PATIENT-SERVICE` | 8082 | `healthconnect_patient` | Patient CRUD; BCrypt-hashed patient passwords |
| `practitioner-service` | `PRACTITIONER-SERVICE` | 8083 | `healthconnect_practitioner` | Practitioner CRUD |
| `appointment-service` | `APPOINTMENT-SERVICE` | 8084 | `healthconnect_appointment` | Appointment CRUD and patient/practitioner reference checks |
| `prescription-service` | `PRESCRIPTION-SERVICE` | 8085 | `healthconnect_prescription` | Prescription CRUD and appointment reference checks |

For Review 2 load-balancing verification, a second Practitioner Service instance runs on port `8087` under the same Eureka application name. It uses the Practitioner Service database and is routed through the Gateway by Eureka discovery.

## Review 2 API documentation

Springdoc OpenAPI documentation is included in the deployed Review 2 artifacts. All five JSON specifications and Swagger UIs were verified over HTTP:

| Service | OpenAPI JSON | Swagger UI |
|---|---|---|
| Auth | `http://localhost:8086/v3/api-docs` | `http://localhost:8086/swagger-ui/index.html` |
| Patient | `http://localhost:8082/v3/api-docs` | `http://localhost:8082/swagger-ui/index.html` |
| Practitioner | `http://localhost:8083/v3/api-docs` | `http://localhost:8083/swagger-ui/index.html` |
| Appointment | `http://localhost:8084/v3/api-docs` | `http://localhost:8084/swagger-ui/index.html` |
| Prescription | `http://localhost:8085/v3/api-docs` | `http://localhost:8085/swagger-ui/index.html` |

The documentation paths are public; business API routes remain protected by the existing JWT and role rules.

## Maven project structure

```text
HealthConnect/
├── pom.xml
├── eureka-server/
├── security-common/
├── api-gateway/
├── auth-service/
├── patient-service/
├── practitioner-service/
├── appointment-service/
├── prescription-service/
├── scripts/
│   ├── start-backend.ps1
│   ├── start-auth-service.ps1
│   ├── rebuild-auth-service.ps1
│   ├── package-review2.ps1
│   ├── test-review2.ps1
│   ├── verify-review2-live.ps1
│   ├── deploy-review2-backend.ps1
│   └── start-practitioner-replica.ps1
├── postman/
├── docs/
└── frontend/
```

Run the complete Maven test suite from the project root:

```powershell
.\scripts\test-review2.ps1
```

The root POM manages the Spring Boot and Spring Cloud versions. Each backend service is a separate Maven module with its own `pom.xml`, application entry point, configuration, and APIs.

## PostgreSQL setup

Provision one database per service before first startup (for example, from `psql` connected as an administrator). Check first and create only databases that are missing; do not drop or recreate existing databases:

```sql
CREATE DATABASE healthconnect_auth;
CREATE DATABASE healthconnect_patient;
CREATE DATABASE healthconnect_practitioner;
CREATE DATABASE healthconnect_appointment;
CREATE DATABASE healthconnect_prescription;
```

The application expects a local PostgreSQL server at `localhost:5432` by default. Each backend service requires `DB_USERNAME` and `DB_PASSWORD` environment variables; credentials have no source-code defaults. Do not put database passwords in source control.

```powershell
$env:DB_USERNAME = "postgres"
$securePassword = Read-Host "PostgreSQL password" -AsSecureString
$passwordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
try {
    $env:DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPointer)
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer)
    $securePassword.Dispose()
}
```

Do not set a generic `DB_URL` for all services. Without `DB_URL`, each module uses its own database name from `application.yml`. If overriding a URL, use the correct service-specific database.

The services currently use `spring.jpa.hibernate.ddl-auto: update`; Hibernate applies additive schema updates when they start. This is for local demonstration only; use managed migrations for production. No database reset or destructive migration is part of the test workflow.

## Starting the services

Start the backend from the project root with the shared launcher. It resolves Java 21 and Maven (including the local Maven wrapper cache), prompts for missing PostgreSQL credentials, generates a 256-bit Base64 JWT secret when needed, and starts services with the same process environment. The JWT key is saved only in the current Windows user's environment; passwords are not written to project files.

```powershell
Set-Location D:\Onedrive\Desktop\SOA\HealthConnect
.\scripts\start-backend.ps1
```

The default command starts services that are not already running. Add `-Restart` to restart only positively identified HealthConnect business services; the Eureka Server and unrecognized processes are left untouched. Add `-RotateJwtSecret` only when intentionally rotating the shared key, since it invalidates existing tokens. The launcher packages the Maven reactor before stopping any service. Logs are written to `%LOCALAPPDATA%\HealthConnect\logs`.

### Restarting the full Review 2 deployment after a laptop reboot

The verified Review 2 JARs remain under each module's `target` directory. From a new PowerShell window, start PostgreSQL if needed, start the base backend services from their existing JARs, then reapply the Review 2 business-service JARs and Practitioner replica:

```powershell
$postgres = Get-Service -Name 'postgresql-x64-18'
if ($postgres.Status -ne 'Running') {
    Start-Service -Name $postgres.Name
}

Set-Location 'D:\Onedrive\Desktop\SOA\HealthConnect'
.\scripts\start-backend.ps1 -SkipBuild
.\scripts\deploy-review2-backend.ps1
```

The scripts reuse the current user's JWT secret and securely prompt for PostgreSQL credentials if required. They do not print or embed secrets. If the Review 2 JARs are missing, first run `.\scripts\package-review2.ps1`; if the base JARs are missing, omit `-SkipBuild` from `start-backend.ps1`. The deployment script restarts the five business services and starts the `8087` Practitioner replica; it leaves the healthy Eureka Server and Gateway alone.

Start the frontend in a separate PowerShell window:

```powershell
Set-Location 'D:\Onedrive\Desktop\SOA\HealthConnect\frontend'
npm run dev
```

The public healthcare website is at `http://localhost:5173/`; the separate faculty dashboard remains at `http://localhost:5173/review2`.

To start only Auth after confirming the executable JAR is present, run:

```powershell
.\scripts\start-auth-service.ps1
```

It preserves the configured JWT key and database URL, prompts securely for missing PostgreSQL credentials, then checks Auth health. It can also verify login and JWT verification using an existing account entered at local prompts; it does not create accounts.

If Auth packaging fails because its running JAR is locked, use the Auth-only recovery script:

```powershell
.\scripts\rebuild-auth-service.ps1
```

It validates the supplied PostgreSQL credentials against `healthconnect_auth` before stopping anything, rebuilds only `auth-service` and its required modules, provisions synthetic ADMIN and PRACTITIONER demo accounts through the local-only profile, then starts the rebuilt Auth JAR and checks health/Eureka even if provisioning fails. The PostgreSQL password is requested with a secure prompt when it is not already available in the process environment. The script preserves the existing JWT key, keeps a local JAR backup only when it is an executable Spring Boot archive, and does not restart other services or modify existing accounts.

<!-- Obsolete per-module launch commands retained for historical reference; use scripts/start-backend.ps1 instead.
1. Start the registry:

   ```powershell
   & $mvn -pl eureka-server spring-boot:run
   ```

2. Start Auth Service:

   ```powershell
   $secretBytes = New-Object byte[] 32
   $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
   $rng.GetBytes($secretBytes)
   $rng.Dispose()
   $env:JWT_SECRET = [Convert]::ToBase64String($secretBytes)
   $env:DB_USERNAME = "postgres"
   $env:DB_PASSWORD = "<your PostgreSQL password>"
   & $mvn -pl auth-service spring-boot:run
   ```

3. Start Patient Service:

   ```powershell
   $env:DB_USERNAME = "postgres"
   $env:DB_PASSWORD = "<your PostgreSQL password>"
   & $mvn -pl patient-service spring-boot:run
   ```

4. Start Practitioner Service:

   ```powershell
   $env:DB_USERNAME = "postgres"
   $env:DB_PASSWORD = "<your PostgreSQL password>"
   & $mvn -pl practitioner-service spring-boot:run
   ```

5. Start Appointment Service after Patient and Practitioner are registered:

   ```powershell
   $env:DB_USERNAME = "postgres"
   $env:DB_PASSWORD = "<your PostgreSQL password>"
   & $mvn -pl appointment-service spring-boot:run
   ```

6. Start Prescription Service after Appointment Service is registered:

   ```powershell
   $env:DB_USERNAME = "postgres"
   $env:DB_PASSWORD = "<your PostgreSQL password>"
   & $mvn -pl prescription-service spring-boot:run
   ```

-->

The Eureka dashboard is [http://localhost:8761](http://localhost:8761). The API Gateway is on port `8080`; Auth `8086`, Patient `8082`, Practitioner `8083`, Appointment `8084`, and Prescription `8085`. Port `8081` is occupied by an unidentified process and is not changed by the launcher.

## REST API endpoints

### API Gateway and Auth Service

The Gateway is `http://localhost:8080`; direct Auth URL is `http://localhost:8086`. Gateway routes preserve `/auth/**` and `/api/**` paths and validate bearer tokens before forwarding protected requests.

| Method | Path | Authentication | Result |
|---|---|---|---|
| `POST` | `/auth/register` | Public | Creates an account; returns user ID, name, and email, never the password/hash |
| `POST` | `/auth/login` | Public | Checks BCrypt password and returns a signed JWT |
| `GET` | `/auth/verify` | Bearer JWT required | Verifies the token and returns validity, subject, and role |
| `POST` | `/auth/admin/users` | `ADMIN` | Creates a PATIENT or PRACTITIONER account |
| `GET` | `/auth/admin/users` | `ADMIN` | Lists account DTOs |
| `PUT` | `/auth/admin/users/{userId}/role` | `ADMIN` | Updates an account role; ADMIN cannot be assigned |

Register request:

```json
{
  "name": "Alex Demo",
  "email": "alex.demo@example.test",
  "password": "DemoPassword-2026!"
}
```

Login request:

```json
{
  "email": "alex.demo@example.test",
  "password": "DemoPassword-2026!"
}
```

The login response contains `token`, `tokenType` (`Bearer`), and `expiresIn` in seconds. JWT claims include `userId` and a `roles` list. Public registration always creates a PATIENT account; privileged roles can only be provisioned by an administrator. Invalid or expired tokens return HTTP 401.

### Patient Service

Base URL: `http://localhost:8082`; base path: `/api/patients`.

| Method | Path | Access |
|---|---|---|
| `POST` | `/api/patients` | PATIENT creates only their own email profile; ADMIN |
| `GET` | `/api/patients` | ADMIN |
| `GET` | `/api/patients/me` | PATIENT |
| `GET` | `/api/patients/{patientId}` | ADMIN or owning PATIENT |
| `PUT` | `/api/patients/me` | PATIENT updates own profile |
| `PUT` | `/api/patients/{patientId}` | ADMIN or owning PATIENT |
| `DELETE` | `/api/patients/{patientId}` | ADMIN; HTTP 204 |

Patient create/update request:

```json
{
  "name": "Alex Demo",
  "email": "alex.patient@example.test",
  "password": "PatientPassword-2026!",
  "medicalHistorySummary": "Seasonal allergies"
}
```

Name, valid email, and password are required. The password is BCrypt-hashed before storage; response DTOs intentionally omit both password and hash. A password is required in PUT requests too, and PUT updates the password hash.

Duplicate emails are rejected case-insensitively with HTTP 409. Bean validation failures return HTTP 400. The response never includes the stored password hash.

### Practitioner Service

Base URL: `http://localhost:8083`; base path: `/api/practitioners`.

| Method | Path | Access |
|---|---|---|
| `POST` | `/api/practitioners` | ADMIN |
| `GET` | `/api/practitioners` | PATIENT sees available practitioners; ADMIN sees all; optional specialization filter |
| `GET` | `/api/practitioners/{practitionerId}` | ADMIN, PATIENT (available records), or owning PRACTITIONER |
| `GET` | `/api/practitioners/me` | PRACTITIONER |
| `PUT` | `/api/practitioners/{practitionerId}` | ADMIN |
| `PUT` | `/api/practitioners/me` | PRACTITIONER updates own profile |
| `PATCH` | `/api/practitioners/{practitionerId}/availability` | ADMIN |
| `PATCH` | `/api/practitioners/me/availability` | PRACTITIONER updates own availability |
| `DELETE` | `/api/practitioners/{practitionerId}` | ADMIN; HTTP 204 |

Practitioner create/update request:

```json
{
  "name": "Dr. Jordan Lee",
  "specialization": "Cardiology",
  "consultationFee": 500.00,
  "availabilityStatus": "AVAILABLE",
  "authUserId": 2
}
```

Create a PRACTITIONER Auth account through the ADMIN endpoint first and use its returned `userId` as `authUserId`. Invalid input returns HTTP 400 and a missing practitioner returns HTTP 404. Practitioner profiles link to an Auth user ID without a cross-database JPA relationship.

### Appointment Service

Base URL: `http://localhost:8084`; base path: `/api/appointments`.

| Method | Path | Access |
|---|---|---|
| `POST` | `/api/appointments` | PATIENT (own profile) or ADMIN |
| `GET` | `/api/appointments` | PATIENT/PRACTITIONER see own appointments; ADMIN can filter or list |
| `GET` | `/api/appointments/{appointmentId}` | Owning PATIENT, assigned PRACTITIONER, or ADMIN |
| `PUT` | `/api/appointments/{appointmentId}` | ADMIN |
| `PATCH` | `/api/appointments/{appointmentId}/status` | PATIENT cancels own; assigned PRACTITIONER confirms/completes; ADMIN |
| `DELETE` | `/api/appointments/{appointmentId}` | PATIENT cancels own or ADMIN; HTTP 204 |

Requests require positive patient and practitioner IDs and a future ISO local date-time. Appointment creation/update resolves those IDs through `patient-service` and `practitioner-service` using Eureka and Spring Cloud LoadBalancer. Missing referenced records return 404; unavailable dependencies return 503. New bookings start as `SCHEDULED`; allowed transitions are `SCHEDULED` → `CONFIRMED` or `CANCELLED`, and `CONFIRMED` → `COMPLETED` or `CANCELLED`. DELETE cancels an active booking instead of removing its history; a completed appointment cannot be cancelled. A conflict is defined as the same practitioner and exact appointment timestamp (the model has no appointment-duration field). The repository checks existing active bookings and a database unique key protects concurrent booking attempts.

```json
{
  "patientId": 1,
  "practitionerId": 1,
  "appointmentTime": "2030-01-15T10:00:00",
  "appointmentStatus": "SCHEDULED"
}
```

### Prescription Service

Base URL: `http://localhost:8085`; base path: `/api/prescriptions`.

| Method | Path | Access |
|---|---|---|
| `POST` | `/api/prescriptions` | Assigned PRACTITIONER or ADMIN; appointment must be COMPLETED |
| `GET` | `/api/prescriptions?appointmentId={id}` | Authenticated user authorized for that appointment |
| `GET` | `/api/prescriptions` | ADMIN |
| `GET` | `/api/prescriptions/{prescriptionId}` | Authenticated user authorized for the appointment |
| `PUT` | `/api/prescriptions/{prescriptionId}` | Assigned PRACTITIONER or ADMIN |
| `DELETE` | `/api/prescriptions/{prescriptionId}` | Assigned PRACTITIONER or ADMIN; voids and retains the record |

The Gateway and Prescription Service require `Authorization: Bearer <JWT>`. The referenced appointment must exist and be `COMPLETED`, checked through `appointment-service` using Eureka and Spring Cloud LoadBalancer. The issuing date is assigned by the service. Voided prescriptions remain available for history, and cannot be updated.

```json
{
  "appointmentId": 1,
  "medicationDetails": "Medication name and dosage",
  "instructions": "Take as directed"
}
```

### Response and error behavior

Successful creates return HTTP 201; reads and updates return HTTP 200; DELETE operations return HTTP 204. Invalid input returns HTTP 400, missing or invalid JWTs return HTTP 401, insufficient roles return HTTP 403, missing resources return HTTP 404, and duplicate data, booking conflicts, invalid status transitions, or updates to voided prescriptions return HTTP 409. Service dependency failures return HTTP 503. API errors use `timestamp`, `status`, `error`, `message`, and `path`.

### Role permissions

| Role | Main permissions |
|---|---|
| `PATIENT` | Own patient profile; browse available practitioners; book/view/cancel own appointments; access prescriptions for own appointments |
| `PRACTITIONER` | Own practitioner profile and availability; view assigned appointments; confirm/complete assigned consultations; create/update/void prescriptions for assigned completed consultations |
| `ADMIN` | Manage patient/practitioner records and authorized administrative operations |

### Database ownership and relationships

| Service | Owned table | Stored cross-service IDs |
|---|---|---|
| Auth | `auth_users` | None |
| Patient | `patients` | None |
| Practitioner | `practitioners` | None |
| Appointment | `appointments` | `patientId`, `practitionerId` |
| Prescription | `prescriptions` | `appointmentId` |

These are API-validated identifiers, not cross-database foreign keys or JPA relationships. Patient email has a uniqueness constraint; appointments have a unique nullable active-booking key for practitioner/time collision protection. Appointment cancellation and prescription voiding retain their records.

## Postman / VS Code REST Client demonstration

Import [`postman/HealthConnect-Review1.postman_collection.json`](./postman/HealthConnect-Review1.postman_collection.json) into Postman. Its collection variables default to the localhost ports above and its examples use synthetic data. Run Auth registration and login first; the login request stores a JWT for prescription write requests. Run Patient and Practitioner create requests before creating an appointment, then complete that appointment before creating a prescription. The optional cleanup folder includes physical deletion only for the synthetic patient/practitioner; appointment cancellation works only before completion. Appointment and prescription history is retained. The Auth registration has no delete endpoint and remains in its database.

For manual Postman requests, select **Body → raw → JSON** and set `Content-Type: application/json`. For token verification, add `Authorization: Bearer <token copied from the login response>`.

Alternatively, install the VS Code **REST Client** extension and paste this sequence into a `.http` scratch file. Run registration, then login, copy the returned token, replace `PASTE_LOGIN_TOKEN_HERE`, and run verification:

```http
@authBase = http://localhost:8086
@patientBase = http://localhost:8082
@practitionerBase = http://localhost:8083
@appointmentBase = http://localhost:8084
@prescriptionBase = http://localhost:8085
@token = PASTE_LOGIN_TOKEN_HERE

### Register
POST {{authBase}}/auth/register
Content-Type: application/json

{
  "name": "Exam Demo",
  "email": "exam.demo@example.test",
  "password": "ExamPassword-2026!"
}

### Login
POST {{authBase}}/auth/login
Content-Type: application/json

{
  "email": "exam.demo@example.test",
  "password": "ExamPassword-2026!"
}

### Verify the copied JWT
GET {{authBase}}/auth/verify
Authorization: Bearer {{token}}

### List patients
GET {{patientBase}}/api/patients

### List practitioners
GET {{practitionerBase}}/api/practitioners
```

Appointment requests require existing patient and practitioner records and all referenced services to be registered and healthy. Prescription requests require an authenticated token and a completed appointment.

The Postman collection is named **HealthConnect Review 2** and groups service requests, Gateway security/workflow checks, OpenAPI requests, and sequential load-balancing checks. Login requests save JWTs into role-specific collection variables. All password and token variables, including `syntheticAuthPassword` and `syntheticPatientPassword`, are blank by default; enter them only in your local Postman environment and do not export or commit populated values. OpenAPI requests assert HTTP 200 and an OpenAPI version; workflow/security requests include expected positive and negative status assertions. The load-balancing requests assert the `X-HealthConnect-Instance` header and that consecutive responses identify different Practitioner instances.

## Automated tests

The Review 2 implementation was validated with the full Maven test suite:

```powershell
& $mvn -B test
```

**Recorded result:** 40 tests passed, 0 failed, 0 errored, and 0 skipped across the Maven reactor. Focused Gateway/Practitioner verification also passed 13 tests. Patient, Practitioner, Appointment, and Prescription automated tests use isolated in-memory H2 databases; they do not reset or delete configured PostgreSQL data. Appointment and prescription tests mock cross-service validators; live Eureka discovery is verified separately.

Run live JWT, role, direct-service, and load-balancing checks with a newly generated synthetic account using the existing JWT secret:

```powershell
.\scripts\verify-review2-live.ps1
```

The script does not print passwords, tokens, or the JWT secret. It adds a synthetic Auth user; Auth has no user-delete endpoint, so that account remains as test data.

To package the Review 2 artifacts beside the original service JARs (without overwriting JAR names used by current processes), use:

```powershell
.\scripts\package-review2.ps1
```

The script resolves the configured Maven installation/cache, builds with the `-review2` filename suffix and tests skipped, validates each executable Spring Boot manifest and application class, and checks that original JAR metadata is unchanged. The full tests should be run separately as above; do not treat packaging as a substitute for tests.

The Review 2 artifacts are deployed. To intentionally redeploy them later, run this from a local PowerShell window; it restarts the five business services:

```powershell
.\scripts\deploy-review2-backend.ps1
```

The script uses validated `-review2` JARs, keeps Eureka and the Gateway untouched, and starts a second Practitioner instance on port `8087`. It reuses the configured JWT secret and prompts locally for missing PostgreSQL credentials; it does not store or print credentials. Do not rerun it unless you intend to restart those services.

## JWT authentication workflow

1. `POST /auth/register` validates name, email, and password; BCrypt hashes the password before saving. The response is a password-free user DTO.
2. `POST /auth/login` looks up the normalized email and compares the submitted password with the stored BCrypt hash.
3. On success, Auth issues an HMAC-SHA256 signed JWT containing the email subject, `userId`, roles, and expiry.
4. The client sends `Authorization: Bearer <token>` to `/auth/verify` and protected Gateway/domain routes. Services validate signatures and expiry locally; internal reference lookups forward the caller's token.
5. Registration creates only PATIENT accounts. ADMIN provisions practitioner accounts. Missing/invalid tokens return HTTP 401; insufficient roles return HTTP 403.

The startup script generates a 256-bit Base64 JWT key locally when no key is configured and stores it in the current Windows user's environment. The same value is passed to Auth, Gateway, and all resource services. Database passwords are entered at the PowerShell prompt or supplied through process environment variables; neither secret is committed to this project.

## Implemented and pending

The backend includes JWT role enforcement at the Gateway and resource services, account/profile ownership checks, discovery-based cross-service validation, and separate PostgreSQL databases. Remaining production work includes database migrations, monitoring/deployment hardening, refresh tokens, password reset, and end-to-end automation against isolated PostgreSQL instances. Those items are outside this review implementation.

## Review 2 verification status

Verified live on 2026-11-28:

- Eureka (`8761`), Gateway (`8080`), Auth (`8086`), Patient (`8082`), Practitioner (`8083` and `8087`), Appointment (`8084`), and Prescription (`8085`) health endpoints returned HTTP 200. Eureka reported all six applications `UP`, with both Practitioner instances registered `UP`.
- All five business-service OpenAPI JSON endpoints returned HTTP 200 with OpenAPI `3.1.0` and service-specific titles; all five Swagger UI endpoints returned HTTP 200.
- Twenty consecutive authenticated Gateway practitioner-directory requests returned HTTP 200 and instance headers for both `practitioner-service:8083` and `practitioner-service:8087`.
- Live synthetic JWT checks: registration `201`; login and verification `200` with PATIENT role and 3600-second expiry; malformed, tampered, expired-signed, and missing tokens returned `401`; a PATIENT request to the ADMIN-only patient list returned `403`. Direct Patient and Practitioner APIs also enforced authentication/role checks (`401`/`403`) while an authorized directory request returned `200`.
- Through the public frontend, synthetic patient registration created a profile and opened the patient dashboard. Three live Practitioner records were displayed. A real appointment request for an available practitioner was confirmed in the UI; cancellation returned HTTP `200` and `CANCELLED`. The synthetic profile and cancelled appointment are retained in the database; no existing data was deleted.
- Through the Review 2 frontend, synthetic registration/login returned `201`/`200`; the dashboard showed `6 / 6` registered applications and seven Eureka instances (the extra instance is the Practitioner replica). Its patient-role smoke suite passed **7/7** checks, including successful practitioner browsing and `403` restrictions for ADMIN-only and PRACTITIONER-only actions. The practitioner-create UI was correctly disabled for PATIENT.
- The default public route, login/registration copy, patient dashboard, and practitioner-facing copy were audited and use healthcare-oriented language without academic or backend terminology. The technical faculty dashboard remains separate at `/review2`; the browser title is `HealthConnect — Care, connected`.
- The locally DPAPI-encrypted demo-account vault and provisioning success log are present. Without printing or exposing the stored credentials, ADMIN and PRACTITIONER login each returned HTTP `200`, and `/auth/verify` returned HTTP `200` with the expected role. ADMIN account listing and practitioner directory both returned `200`; PRACTITIONER own-profile and appointment reads both returned `200`.
- The full Maven test suite passed: **40 tests, 0 failures, 0 errors, 0 skipped**. The frontend production build passed. Previous Review 1 verification recorded 41 Gateway API checks passing.
- Postman now includes five OpenAPI checks and two sequential Gateway load-balancing checks. Password and token variables are blank by default.

**Role workflow limitation:** The user confirmed signing in as ADMIN and PRACTITIONER through `/review2`, but the browser was signed out before dashboard contents could be inspected. Practitioner status/prescription actions and ADMIN CRUD therefore remain unverified through the frontend. The credentials are stored in the local Windows-user DPAPI vault; to view them privately, run `.\scripts\show-demo-accounts.ps1 -Reveal` in a local PowerShell window and enter them directly in the frontend. Never paste the output into chat, Postman exports, or committed files. The protected role APIs and role claims were verified through the Gateway; earlier Gateway checks covered practitioner consultation and prescription workflows.

**GitHub readiness:** No `.git` directory exists in this workspace, so branch, remote, tracked-file, and commit status cannot be assessed; no commit or push was made. `.gitignore` now excludes local environment files, private-key formats, logs, build output, and `node_modules`. No `.env` or private-key files were found, and Postman password/token variables are blank. Use the actual project Git clone and review `git status` before publishing.

The launcher resolves the cached Maven and Java 21 installations even when `mvn` is not on the current shell's `PATH`. Earlier project notes flagged an unrelated process on port `8081`; it was not terminated and was not rechecked during this Review 2 verification.
