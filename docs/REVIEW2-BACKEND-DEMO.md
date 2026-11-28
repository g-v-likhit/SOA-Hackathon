# Review 2 Backend Demonstration

## What is verified

- Full Maven tests: 40 passed, 0 failed, 0 errors, 0 skipped.
- Focused Gateway and Practitioner tests: 13 passed.
- Eight health endpoints returned HTTP 200: Eureka, Gateway, Auth, Patient, Practitioner on `8083` and `8087`, Appointment, and Prescription.
- Eureka reported all six applications `UP`, including both Practitioner instances.
- All five OpenAPI JSON and Swagger UI endpoints returned HTTP 200; each OpenAPI document reported version `3.1.0`.
- Twenty authenticated Gateway practitioner-directory requests returned HTTP 200 and instance headers for both `practitioner-service:8083` and `practitioner-service:8087`.
- Live synthetic JWT checks passed: registration `201`, login/verify `200`, 3600-second expiry, missing/malformed/tampered/expired token `401`, and PATIENT access to an ADMIN-only list `403`. Direct Patient and Practitioner APIs also enforced authentication and roles.
- Through the patient-facing frontend, a synthetic registration created a profile and opened the patient dashboard; three real practitioner records appeared. An appointment request was confirmed, then cancelled with HTTP 200 and `CANCELLED`. The synthetic profile and cancelled appointment remain in the database.
- Through the Review 2 frontend, synthetic registration/login returned `201`/`200`; the dashboard displayed `6 / 6` applications and seven registered Eureka instances. Its patient-role smoke suite passed **7/7** checks, including successful browsing and expected denials for ADMIN-only and PRACTITIONER-only actions.
- The DPAPI-encrypted local demo-account vault and provisioning success log are present. Without printing or exposing credentials, ADMIN and PRACTITIONER login each returned HTTP `200`; their `/auth/verify` requests returned `200` with the expected role. ADMIN account listing and practitioner directory returned `200`; PRACTITIONER own-profile and appointment reads returned `200`.
- The frontend production build passed. Previous Review 1 verification recorded 41 Gateway API checks passing.

## Services and repeatable checks

The Review 2 artifacts are deployed and running. Do not rerun deployment unless intentionally restarting the five business services. To repeat automated and live checks:

```powershell
Set-Location D:\Onedrive\Desktop\SOA\HealthConnect
.\scripts\test-review2.ps1
.\scripts\verify-review2-live.ps1
```

The live verification script creates a synthetic Auth user and never prints credentials or JWTs. Auth has no user-delete endpoint, so that synthetic account remains as test data. Packaging uses the `-review2` suffix to avoid overwriting original service JARs.

## Service URLs

| Component | URL |
|---|---|
| Eureka dashboard | `http://localhost:8761` |
| API Gateway | `http://localhost:8080` |
| Auth Service | `http://localhost:8086` |
| Patient Service | `http://localhost:8082` |
| Practitioner Service | `http://localhost:8083` |
| Practitioner replica | `http://localhost:8087` |
| Appointment Service | `http://localhost:8084` |
| Prescription Service | `http://localhost:8085` |

Swagger UI URLs (verified HTTP 200):

- Auth: `http://localhost:8086/swagger-ui/index.html`
- Patient: `http://localhost:8082/swagger-ui/index.html`
- Practitioner: `http://localhost:8083/swagger-ui/index.html`
- Appointment: `http://localhost:8084/swagger-ui/index.html`
- Prescription: `http://localhost:8085/swagger-ui/index.html`

OpenAPI JSON is at `/v3/api-docs` on each corresponding service port.

## Postman demo

Import `postman/HealthConnect-Review1.postman_collection.json` (named **HealthConnect Review 2**) into Postman. It has service folders, Gateway workflow/security requests, OpenAPI checks, and sequential load-balancing requests. Login requests capture tokens into role-specific collection variables. All password and token variables are blank by default; enter values only in a local Postman environment and do not export or commit populated values. The synthetic auth/patient passwords are also local variables, not hardcoded in the collection.

The synthetic ADMIN and PRACTITIONER credentials are available only in the current Windows user's encrypted vault. To view them, run `.\scripts\show-demo-accounts.ps1 -Reveal` in a private local PowerShell window and enter them directly into the frontend or a local Postman environment. Do not paste credentials into chat or commit/export populated environments.

Suggested order:

1. Use the existing ADMIN account to provision a synthetic PRACTITIONER account/profile.
2. Log in as the practitioner and verify the role response and `/api/practitioners/me`.
3. Register/log in as two synthetic patients; create profiles and confirm cross-patient reads are rejected.
4. Book an appointment as a patient, confirm and complete it as the assigned practitioner, issue a prescription, then retrieve it as the patient.
5. Run negative cases for missing JWT and insufficient roles. Live checks verified malformed, expired-signed, and tampered JWTs return `401`.
6. Open each Swagger UI and run the OpenAPI Postman requests; all five currently return HTTP 200 with OpenAPI `3.1.0`.
7. With a PATIENT token saved in `patientJwt`, run the two requests in **Gateway Load Balancing** in order; they assert the distinct Practitioner instance headers.

The user confirmed signing in as ADMIN and PRACTITIONER through `/review2`, but the browser was signed out before dashboard contents could be inspected. ADMIN CRUD and PRACTITIONER dashboard/status/prescription actions remain unverified through the frontend. The privileged logins and protected read APIs were verified through the Gateway. Security remains enabled; the PATIENT view correctly disables ADMIN practitioner-create actions and rejects role-restricted smoke tests. Appointment cancellation and prescription voiding retain history; avoid physical cleanup requests unless using disposable test records.

## Demonstrate Practitioner load balancing

Both Practitioner instances are currently `UP`. Twenty consecutive requests were observed through the Gateway, with responses from both instances. To reproduce using a PATIENT JWT locally, the secure prompt below does not echo the token. Each response identifies its serving instance through `X-HealthConnect-Instance`.

```powershell
$secureToken = Read-Host 'PATIENT JWT' -AsSecureString
$tokenPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureToken)
try {
    $token = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($tokenPointer)
    $headers = @{ Authorization = "Bearer $token" }
    $instances = 1..12 | ForEach-Object {
        $response = Invoke-WebRequest `
            -Uri 'http://localhost:8080/api/practitioners' `
            -Headers $headers `
            -UseBasicParsing `
            -TimeoutSec 10
        $response.Headers['X-HealthConnect-Instance']
        Start-Sleep -Milliseconds 150
    }
    $instances | Group-Object | Select-Object Name, Count
    if (@($instances | Select-Object -Unique).Count -lt 2) {
        throw 'Only one Practitioner instance was observed; check Eureka registration and Gateway discovery.'
    }
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($tokenPointer)
    $token = $null
    $secureToken.Dispose()
}
```

Expected distinct values are `practitioner-service:8083` and `practitioner-service:8087`.

## GitHub readiness

The current workspace has no `.git` directory, so branch, remote, and tracked-file status could not be verified; no commit or push was made. `.gitignore` excludes environment files, private-key formats, logs, build output, and `node_modules`. No `.env` or private-key files were found, and Postman password/token variables are blank. Verify `git status` in the actual Git clone before publishing.
