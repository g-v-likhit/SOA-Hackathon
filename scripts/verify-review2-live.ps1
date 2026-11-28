[CmdletBinding()]
param(
    [string]$GatewayBase = 'http://localhost:8080'
)

$ErrorActionPreference = 'Stop'
$script:failures = 0

function ConvertTo-Base64Url {
    param([byte[]]$Bytes)
    return [Convert]::ToBase64String($Bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
}

function Get-HttpResult {
    param(
        [Parameter(Mandatory = $true)][string]$Uri,
        [hashtable]$Headers = @{}
    )
    try {
        $response = Invoke-WebRequest -Uri $Uri -Headers $Headers -UseBasicParsing -TimeoutSec 8 -ErrorAction Stop
        return [pscustomobject]@{
            Status = [int]$response.StatusCode
            Instance = $response.Headers['X-HealthConnect-Instance']
        }
    } catch {
        $status = 0
        if ($_.Exception.Response -and $_.Exception.Response.StatusCode) {
            $status = [int]$_.Exception.Response.StatusCode
        }
        return [pscustomobject]@{ Status = $status; Instance = $null }
    }
}

function Assert-Status {
    param(
        [Parameter(Mandatory = $true)][string]$Name,
        [Parameter(Mandatory = $true)][int]$Actual,
        [Parameter(Mandatory = $true)][int]$Expected
    )
    $passed = $Actual -eq $Expected
    if (-not $passed) { $script:failures++ }
    Write-Host "$Name`: HTTP $Actual (expected $Expected) - $(if ($passed) { 'PASS' } else { 'FAIL' })"
}

$guid = [Guid]::NewGuid().ToString('N')
$email = "review2-$guid@example.test"
$password = "Synthetic-$guid-A9!"
$jwtSecret = if ($env:JWT_SECRET) { $env:JWT_SECRET } else {
    [Environment]::GetEnvironmentVariable('JWT_SECRET', 'User')
}
if (-not $jwtSecret) {
    throw 'The existing JWT_SECRET is unavailable; no secret will be generated or rotated.'
}

$keyBytes = $null
$hmac = $null
$token = $null
$expiredToken = $null
$tamperedToken = $null
try {
    $registerBody = @{
        name = 'Synthetic Review2 Verification Patient'
        email = $email
        password = $password
    } | ConvertTo-Json -Compress
    try {
        $registrationResponse = Invoke-WebRequest -Uri "$GatewayBase/auth/register" -Method Post `
            -ContentType 'application/json' -Body $registerBody -UseBasicParsing -TimeoutSec 10 -ErrorAction Stop
        $registrationStatus = [int]$registrationResponse.StatusCode
    } catch {
        $registrationStatus = 0
        if ($_.Exception.Response -and $_.Exception.Response.StatusCode) {
            $registrationStatus = [int]$_.Exception.Response.StatusCode
        }
    }
    Assert-Status -Name 'Synthetic account registration' -Actual $registrationStatus -Expected 201
    if ($registrationStatus -ne 201) {
        throw 'Registration did not succeed; remaining live checks require a fresh synthetic account.'
    }

    $loginBody = @{ email = $email; password = $password } | ConvertTo-Json -Compress
    $login = Invoke-RestMethod -Uri "$GatewayBase/auth/login" -Method Post -ContentType 'application/json' `
        -Body $loginBody -TimeoutSec 10 -ErrorAction Stop
    $token = $login.token
    if (-not $token) { throw 'Auth login returned no token.' }
    Assert-Status -Name 'Synthetic account login/JWT issuance' -Actual 200 -Expected 200
    Write-Host "Issued token lifetime: $($login.expiresIn) seconds (token withheld)."

    $authorizedHeaders = @{ Authorization = "Bearer $token" }
    $verified = Invoke-RestMethod -Uri "$GatewayBase/auth/verify" -Headers $authorizedHeaders `
        -TimeoutSec 8 -ErrorAction Stop
    $valid = $verified.valid -eq $true
    $role = if ($verified.roles) { $verified.roles -join ',' } else { [string]$verified.role }
    Write-Host "JWT verification: HTTP 200, valid=$valid, role=$role (token withheld)."
    if (-not $valid -or $role -notmatch 'PATIENT') { $script:failures++ }

    $practitionerResult = Get-HttpResult -Uri "$GatewayBase/api/practitioners" -Headers $authorizedHeaders
    Assert-Status -Name 'Patient practitioner-directory access' -Actual $practitionerResult.Status -Expected 200

    $adminListResult = Get-HttpResult -Uri "$GatewayBase/api/patients" -Headers $authorizedHeaders
    Assert-Status -Name 'Patient denied ADMIN-only list' -Actual $adminListResult.Status -Expected 403

    $missingResult = Get-HttpResult -Uri "$GatewayBase/api/patients/me"
    Assert-Status -Name 'Missing-token rejection' -Actual $missingResult.Status -Expected 401

    $invalidResult = Get-HttpResult -Uri "$GatewayBase/api/patients/me" -Headers @{
        Authorization = 'Bearer not-a-valid-signed-jwt'
    }
    Assert-Status -Name 'Malformed-token rejection' -Actual $invalidResult.Status -Expected 401

    $tokenParts = $token.Split('.')
    $signaturePrefix = if ($tokenParts[2][0] -eq 'A') { 'B' } else { 'A' }
    $tamperedToken = "$($tokenParts[0]).$($tokenParts[1]).$signaturePrefix$($tokenParts[2].Substring(1))"
    $tamperedResult = Get-HttpResult -Uri "$GatewayBase/auth/verify" -Headers @{
        Authorization = "Bearer $tamperedToken"
    }
    Assert-Status -Name 'Tampered-token rejection' -Actual $tamperedResult.Status -Expected 401

    $now = [DateTimeOffset]::UtcNow
    $header = ConvertTo-Base64Url ([Text.Encoding]::UTF8.GetBytes('{"alg":"HS256","typ":"JWT"}'))
    $claims = @{
        iss = 'healthconnect-auth'
        sub = $email
        userId = 1
        roles = @('PATIENT')
        iat = $now.AddMinutes(-10).ToUnixTimeSeconds()
        exp = $now.AddMinutes(-5).ToUnixTimeSeconds()
    } | ConvertTo-Json -Compress
    $payload = ConvertTo-Base64Url ([Text.Encoding]::UTF8.GetBytes($claims))
    $unsignedToken = "$header.$payload"
    $keyBytes = [Convert]::FromBase64String($jwtSecret)
    $hmac = [System.Security.Cryptography.HMACSHA256]::new($keyBytes)
    $signature = ConvertTo-Base64Url ($hmac.ComputeHash([Text.Encoding]::UTF8.GetBytes($unsignedToken)))
    $expiredToken = "$unsignedToken.$signature"
    $expiredResult = Get-HttpResult -Uri "$GatewayBase/auth/verify" -Headers @{
        Authorization = "Bearer $expiredToken"
    }
    Assert-Status -Name 'Expired signed-token rejection' -Actual $expiredResult.Status -Expected 401

    $directPatientMissing = Get-HttpResult -Uri 'http://localhost:8082/api/patients'
    Assert-Status -Name 'Direct Patient Service missing-token rejection' -Actual $directPatientMissing.Status -Expected 401
    $directPatientRole = Get-HttpResult -Uri 'http://localhost:8082/api/patients' -Headers $authorizedHeaders
    Assert-Status -Name 'Direct Patient Service role enforcement' -Actual $directPatientRole.Status -Expected 403
    $directPractitionerMissing = Get-HttpResult -Uri 'http://localhost:8083/api/practitioners'
    Assert-Status -Name 'Direct Practitioner Service missing-token rejection' -Actual $directPractitionerMissing.Status -Expected 401
    $directPractitionerValid = Get-HttpResult -Uri 'http://localhost:8083/api/practitioners' -Headers $authorizedHeaders
    Assert-Status -Name 'Direct Practitioner Service authorized request' -Actual $directPractitionerValid.Status -Expected 200

    $instances = @()
    for ($index = 0; $index -lt 20; $index++) {
        $result = Get-HttpResult -Uri "$GatewayBase/api/practitioners" -Headers $authorizedHeaders
        if ($result.Status -ne 200) { $script:failures++ }
        if ($result.Instance) { $instances += [string]$result.Instance }
        Start-Sleep -Milliseconds 100
    }
    $uniqueInstances = @($instances | Sort-Object -Unique)
    Write-Host "Gateway load-balancing responses: $($instances.Count)/20 returned instance headers; observed: $($uniqueInstances -join ', ')."
    if ($uniqueInstances -notcontains 'practitioner-service:8083' `
            -or $uniqueInstances -notcontains 'practitioner-service:8087') {
        $script:failures++
    }

    if ($script:failures -gt 0) {
        throw "Live verification completed with $script:failures failed assertion(s)."
    }
    Write-Host 'All synthetic live JWT, authorization, direct-service, and load-balancing assertions passed.'
} finally {
    if ($hmac) { $hmac.Dispose() }
    if ($keyBytes) { [Array]::Clear($keyBytes, 0, $keyBytes.Length) }
    $email = $null
    $password = $null
    $jwtSecret = $null
    $token = $null
    $tamperedToken = $null
    $expiredToken = $null
    $loginBody = $null
}
