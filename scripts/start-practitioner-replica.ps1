[CmdletBinding()]
param(
    [int]$Port = 8087
)

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$jarPath = Join-Path $projectRoot 'practitioner-service\target\practitioner-service-0.0.1-SNAPSHOT-review2.jar'
if (-not (Test-Path -LiteralPath $jarPath)) {
    throw 'The Review 2 Practitioner JAR is missing. Build with -Dhealthconnect.build.name.suffix=-review2.'
}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = $null
try {
    $archive = [IO.Compression.ZipFile]::OpenRead($jarPath)
    $manifestEntry = $archive.GetEntry('META-INF/MANIFEST.MF')
    $applicationClass = $archive.GetEntry(
        'BOOT-INF/classes/com/healthconnect/practitioner/PractitionerServiceApplication.class')
    $libraryEntry = $archive.Entries |
        Where-Object { $_.FullName.StartsWith('BOOT-INF/lib/', [StringComparison]::Ordinal) } |
        Select-Object -First 1
    if ((-not $manifestEntry) -or (-not $applicationClass) -or (-not $libraryEntry)) {
        throw 'The Review 2 Practitioner artifact is not a complete executable Boot JAR.'
    }
    $reader = New-Object IO.StreamReader($manifestEntry.Open())
    try { $manifest = $reader.ReadToEnd() -replace "`r?`n ", '' } finally { $reader.Dispose() }
    if (($manifest -notmatch '(?m)^Main-Class: org\.springframework\.boot\.loader\.') `
            -or ($manifest -notmatch '(?m)^Start-Class: com\.healthconnect\.practitioner\.PractitionerServiceApplication\r?$')) {
        throw 'The Review 2 Practitioner JAR manifest does not identify the expected Spring Boot application.'
    }
} finally {
    if ($archive) { $archive.Dispose() }
}

$listener = Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue |
    Select-Object -First 1
if ($listener) {
    throw "Port $Port is already in use by PID $($listener.OwningProcess); no process was changed."
}

$javaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else {
    [Environment]::GetEnvironmentVariable('JAVA_HOME', 'User')
}
$java = if ($javaHome) { Join-Path $javaHome 'bin\java.exe' } else {
    (Get-Command java.exe -ErrorAction Stop | Select-Object -First 1).Source
}
if (-not (Test-Path -LiteralPath $java)) {
    throw 'The configured Java executable was not found.'
}

$jwtSecret = if ($env:JWT_SECRET) { $env:JWT_SECRET } else {
    [Environment]::GetEnvironmentVariable('JWT_SECRET', 'User')
}
if (-not $jwtSecret) {
    throw 'JWT_SECRET is unavailable. The existing shared secret must be set in the current Windows user environment.'
}
$secretBytes = $null
try {
    $secretBytes = [Convert]::FromBase64String($jwtSecret)
    if ($secretBytes.Length -lt 32) {
        throw 'JWT_SECRET must decode to at least 32 bytes.'
    }
} catch {
    throw 'The existing JWT_SECRET is not valid Base64 or is too short; no secret was changed.'
} finally {
    if ($secretBytes) { [Array]::Clear($secretBytes, 0, $secretBytes.Length) }
}

if ($env:DB_URL) {
    throw 'Remove DB_URL; this replica must use the Practitioner-owned database configured in application.yml.'
}
$dbUsername = if ($env:DB_USERNAME) { $env:DB_USERNAME } else {
    [Environment]::GetEnvironmentVariable('DB_USERNAME', 'User')
}
$dbPassword = if ($env:DB_PASSWORD) { $env:DB_PASSWORD } else {
    [Environment]::GetEnvironmentVariable('DB_PASSWORD', 'User')
}
if (-not $dbUsername) {
    $dbUsername = Read-Host 'PostgreSQL username'
}
if (-not $dbPassword) {
    $securePassword = Read-Host 'PostgreSQL password' -AsSecureString
    $passwordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
    try {
        $dbPassword = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPointer)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer)
        $securePassword.Dispose()
    }
}
if (-not $dbUsername -or -not $dbPassword) {
    throw 'PostgreSQL credentials are required.'
}

$logDirectory = Join-Path $env:LOCALAPPDATA 'HealthConnect\logs'
New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
$stdoutPath = Join-Path $logDirectory "practitioner-service-$Port.log"
$stderrPath = Join-Path $logDirectory "practitioner-service-$Port-error.log"
$arguments = @(
    '-jar',
    "`"$jarPath`"",
    "--server.port=$Port",
    "--eureka.instance.instance-id=practitioner-service:$Port"
)

$oldEnvironment = @{
    DB_USERNAME = $env:DB_USERNAME
    DB_PASSWORD = $env:DB_PASSWORD
    JWT_SECRET = $env:JWT_SECRET
}
$process = $null
try {
    $env:DB_USERNAME = $dbUsername
    $env:DB_PASSWORD = $dbPassword
    $env:JWT_SECRET = $jwtSecret
    $process = Start-Process -FilePath $java -ArgumentList $arguments -WorkingDirectory $projectRoot `
        -PassThru -WindowStyle Hidden -RedirectStandardOutput $stdoutPath -RedirectStandardError $stderrPath
} finally {
    $env:DB_USERNAME = $oldEnvironment.DB_USERNAME
    $env:DB_PASSWORD = $oldEnvironment.DB_PASSWORD
    $env:JWT_SECRET = $oldEnvironment.JWT_SECRET
    $dbPassword = $null
    $jwtSecret = $null
}

$healthUrl = "http://localhost:$Port/actuator/health"
$deadline = (Get-Date).AddSeconds(90)
do {
    if ($process.HasExited) {
        throw "Practitioner replica exited (PID $($process.Id)). Check its local logs under $logDirectory."
    }
    try {
        $health = Invoke-WebRequest -Uri $healthUrl -UseBasicParsing -TimeoutSec 3 -ErrorAction Stop
        if ([int]$health.StatusCode -eq 200) { break }
    } catch {
        Start-Sleep -Seconds 2
    }
} while ((Get-Date) -lt $deadline)

if (-not $health -or [int]$health.StatusCode -ne 200) {
    throw "Practitioner replica did not become healthy. Check $stdoutPath and $stderrPath."
}

$registered = $false
$registrationDeadline = (Get-Date).AddSeconds(45)
do {
    try {
        $registryResponse = Invoke-RestMethod -Uri 'http://localhost:8761/eureka/apps/PRACTITIONER-SERVICE' `
            -Headers @{ Accept = 'application/json' } -TimeoutSec 5 -ErrorAction Stop
        $instances = @($registryResponse.application.instance)
        if ($instances | Where-Object { $_.instanceId -eq "practitioner-service:$Port" -and $_.status -eq 'UP' }) {
            $registered = $true
            break
        }
    } catch {
        Start-Sleep -Seconds 2
    }
    Start-Sleep -Seconds 2
} while ((Get-Date) -lt $registrationDeadline)

if (-not $registered) {
    throw "Replica health is HTTP 200 (PID $($process.Id)), but Eureka registration was not confirmed. Check $stdoutPath."
}

Write-Host "Practitioner replica is healthy and registered: http://localhost:$Port (PID $($process.Id))."
Write-Host "Swagger UI: http://localhost:$Port/swagger-ui/index.html"
Write-Host "Logs: $stdoutPath"
