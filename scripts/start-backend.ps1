[CmdletBinding()]
param(
    [switch]$Restart,
    [switch]$RotateJwtSecret,
    [switch]$SkipBuild,
    [switch]$UseReview2Artifacts,
    [switch]$BusinessServicesOnly
)

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location -LiteralPath $projectRoot

if ($RotateJwtSecret -and -not $Restart) {
    throw 'JWT rotation requires -Restart so every token validator receives the same key.'
}
if ($UseReview2Artifacts -and -not $SkipBuild) {
    throw 'Build the suffixed Review 2 JARs first, then use -SkipBuild -UseReview2Artifacts.'
}
if ($BusinessServicesOnly -and -not $Restart) {
    throw '-BusinessServicesOnly requires -Restart; no service will be restarted otherwise.'
}
if ($RotateJwtSecret -and $BusinessServicesOnly) {
    throw 'JWT rotation cannot be combined with -BusinessServicesOnly because the Gateway would keep the old key.'
}

function Add-UserPathEntry {
    param([Parameter(Mandatory = $true)][string]$Entry)

    $userPath = [Environment]::GetEnvironmentVariable('Path', 'User')
    $entries = @()
    if ($userPath) {
        $entries = @($userPath -split ';' | Where-Object { $_ })
    }
    if (-not ($entries | Where-Object { $_.TrimEnd('\') -ieq $Entry.TrimEnd('\') })) {
        $updatedPath = if ($userPath) { $userPath.TrimEnd(';') + ';' + $Entry } else { $Entry }
        [Environment]::SetEnvironmentVariable('Path', $updatedPath, 'User')
    }

    $processEntries = @($env:Path -split ';' | Where-Object { $_ })
    if (-not ($processEntries | Where-Object { $_.TrimEnd('\') -ieq $Entry.TrimEnd('\') })) {
        $env:Path = $Entry + ';' + $env:Path
    }
}

function Resolve-MavenCommand {
    if ($env:MAVEN_HOME) {
        $candidate = Join-Path $env:MAVEN_HOME 'bin\mvn.cmd'
        if (Test-Path -LiteralPath $candidate) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }

    $pathCommand = Get-Command mvn.cmd -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($pathCommand) {
        return $pathCommand.Source
    }

    $wrapperCache = Join-Path $env:USERPROFILE '.m2\wrapper\dists'
    if (Test-Path -LiteralPath $wrapperCache) {
        $cachedCommand = Get-ChildItem -Path $wrapperCache -Filter 'mvn.cmd' -File -Recurse `
                -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending |
            Select-Object -First 1
        if ($cachedCommand) {
            return $cachedCommand.FullName
        }
    }

    throw 'Maven was not found. Install Maven or set MAVEN_HOME to its installation directory.'
}

function Resolve-JavaHome {
    if ($env:JAVA_HOME -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\java.exe'))) {
        return $env:JAVA_HOME
    }

    $userJavaHome = [Environment]::GetEnvironmentVariable('JAVA_HOME', 'User')
    if ($userJavaHome -and (Test-Path -LiteralPath (Join-Path $userJavaHome 'bin\java.exe'))) {
        return $userJavaHome
    }

    $runningJava = Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.ExecutablePath -and $_.ExecutablePath -match '\\jdk[^\\]*\\bin\\java\.exe$' } |
        Select-Object -First 1
    if ($runningJava) {
        return (Split-Path -Parent (Split-Path -Parent $runningJava.ExecutablePath))
    }

    $javac = Get-Command javac.exe -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($javac -and $javac.Source -match '\\jdk[^\\]*\\bin\\javac\.exe$') {
        return (Split-Path -Parent (Split-Path -Parent $javac.Source))
    }

    return $null
}

function Test-BootJar {
    param(
        [Parameter(Mandatory = $true)][string]$Path,
        [Parameter(Mandatory = $true)][string]$StartClass
    )

    if (-not (Test-Path -LiteralPath $Path)) {
        return $false
    }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = $null
    try {
        $archive = [IO.Compression.ZipFile]::OpenRead($Path)
        $manifestEntry = $archive.GetEntry('META-INF/MANIFEST.MF')
        $classEntry = $archive.GetEntry('BOOT-INF/classes/' + $StartClass.Replace('.', '/') + '.class')
        $libraryEntry = $archive.Entries |
            Where-Object { $_.FullName.StartsWith('BOOT-INF/lib/', [StringComparison]::Ordinal) } |
            Select-Object -First 1
        if (-not $manifestEntry -or -not $classEntry -or -not $libraryEntry) {
            return $false
        }
        $reader = New-Object IO.StreamReader($manifestEntry.Open())
        try {
            $manifest = $reader.ReadToEnd() -replace "`r?`n ", ''
        } finally {
            $reader.Dispose()
        }
        return ($manifest -match '(?m)^Main-Class: org\.springframework\.boot\.loader\.') `
            -and ($manifest -match ('(?m)^Start-Class: ' + [regex]::Escape($StartClass) + '\r?$'))
    } catch {
        return $false
    } finally {
        if ($archive) {
            $archive.Dispose()
        }
    }
}

function New-JwtSecret {
    $bytes = New-Object byte[] 32
    $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $random.GetBytes($bytes)
        return [Convert]::ToBase64String($bytes)
    } finally {
        $random.Dispose()
        [Array]::Clear($bytes, 0, $bytes.Length)
    }
}

function Get-ListenerProcess {
    param([Parameter(Mandatory = $true)][int]$Port)

    $listener = Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if (-not $listener) {
        return $null
    }
    return Get-CimInstance Win32_Process -Filter "ProcessId = $($listener.OwningProcess)" `
        -ErrorAction SilentlyContinue
}

function Test-ExpectedProcess {
    param(
        [Parameter(Mandatory = $true)]$Process,
        [Parameter(Mandatory = $true)]$Service
    )

    if (-not $Process.CommandLine) {
        return $false
    }
    return $Process.CommandLine.IndexOf($Service.MainClass, [StringComparison]::OrdinalIgnoreCase) -ge 0 `
        -or $Process.CommandLine.IndexOf(
            $Service.Module + '\target\', [StringComparison]::OrdinalIgnoreCase) -ge 0
}

function Wait-ForHealth {
    param(
        [Parameter(Mandatory = $true)]$Service,
        [Parameter(Mandatory = $true)][string]$HealthUrl,
        [Parameter()][System.Diagnostics.Process]$Process
    )

    $deadline = (Get-Date).AddSeconds(90)
    $lastError = 'No successful health response was received.'
    do {
        if ($Process -and $Process.HasExited) {
            throw "$($Service.Module) exited during startup. Check its local log files."
        }
        try {
            $response = Invoke-WebRequest -Uri $HealthUrl -UseBasicParsing -TimeoutSec 3 -ErrorAction Stop
            if ([int]$response.StatusCode -eq 200) {
                return
            }
            $lastError = "Health endpoint returned HTTP $($response.StatusCode)."
        } catch {
            $lastError = $_.Exception.Message
        }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)

    throw "$($Service.Module) did not become healthy on port $($Service.Port): $lastError"
}

$mavenCommand = Resolve-MavenCommand
$mavenHome = Split-Path -Parent (Split-Path -Parent $mavenCommand)
$env:MAVEN_HOME = $mavenHome
[Environment]::SetEnvironmentVariable('MAVEN_HOME', $mavenHome, 'User')
Add-UserPathEntry -Entry (Join-Path $mavenHome 'bin')

$javaHome = Resolve-JavaHome
if ($javaHome) {
    $env:JAVA_HOME = $javaHome
    [Environment]::SetEnvironmentVariable('JAVA_HOME', $javaHome, 'User')
    Add-UserPathEntry -Entry (Join-Path $javaHome 'bin')
}
$javaCommand = if ($javaHome) {
    Join-Path $javaHome 'bin\java.exe'
} else {
    (Get-Command java.exe -ErrorAction Stop | Select-Object -First 1).Source
}
$versionStartInfo = New-Object System.Diagnostics.ProcessStartInfo
$versionStartInfo.FileName = $javaCommand
$versionStartInfo.Arguments = '-version'
$versionStartInfo.UseShellExecute = $false
$versionStartInfo.RedirectStandardError = $true
$versionStartInfo.RedirectStandardOutput = $true
$versionProcess = New-Object System.Diagnostics.Process
$versionProcess.StartInfo = $versionStartInfo
[void]$versionProcess.Start()
$javaVersion = $versionProcess.StandardError.ReadToEnd() + $versionProcess.StandardOutput.ReadToEnd()
$versionProcess.WaitForExit()
if ($versionProcess.ExitCode -ne 0 -or $javaVersion -notmatch 'version "21') {
    throw 'Java 21 is required. Set JAVA_HOME to a Java 21 JDK and retry.'
}

if (-not $env:DB_USERNAME) {
    $env:DB_USERNAME = [Environment]::GetEnvironmentVariable('DB_USERNAME', 'User')
}
if (-not $env:DB_USERNAME) {
    $env:DB_USERNAME = Read-Host 'PostgreSQL username'
}
if (-not $env:DB_PASSWORD) {
    $userDbPassword = [Environment]::GetEnvironmentVariable('DB_PASSWORD', 'User')
    if ($userDbPassword) {
        $env:DB_PASSWORD = $userDbPassword
    } else {
        $securePassword = Read-Host 'PostgreSQL password' -AsSecureString
        $passwordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
        try {
            $env:DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPointer)
        } finally {
            [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer)
            $securePassword.Dispose()
        }
    }
}
if (-not $env:DB_USERNAME -or -not $env:DB_PASSWORD) {
    throw 'PostgreSQL credentials are required.'
}
if ($env:DB_URL) {
    throw 'Do not set a shared DB_URL; each service must use its own database URL from application.yml.'
}

if ($RotateJwtSecret) {
    $jwtSecret = New-JwtSecret
    [Environment]::SetEnvironmentVariable('JWT_SECRET', $jwtSecret, 'User')
    $env:JWT_SECRET = $jwtSecret
    Write-Host 'Generated and saved a new 256-bit JWT secret in the current Windows user environment; value withheld.'
} elseif (-not $env:JWT_SECRET) {
    $env:JWT_SECRET = [Environment]::GetEnvironmentVariable('JWT_SECRET', 'User')
    if (-not $env:JWT_SECRET) {
        $env:JWT_SECRET = New-JwtSecret
        [Environment]::SetEnvironmentVariable('JWT_SECRET', $env:JWT_SECRET, 'User')
        Write-Host 'Generated and saved a new 256-bit JWT secret in the current Windows user environment; value withheld.'
    }
}

try {
    $decodedSecret = [Convert]::FromBase64String($env:JWT_SECRET)
    if ($decodedSecret.Length -lt 32) {
        throw 'The decoded JWT_SECRET must contain at least 32 bytes for HS256.'
    }
    [Array]::Clear($decodedSecret, 0, $decodedSecret.Length)
} catch {
    throw 'JWT_SECRET must be valid Base64 encoding of at least 32 bytes.'
}
if (-not $env:JWT_ISSUER) {
    $env:JWT_ISSUER = 'healthconnect-auth'
}

if (-not $SkipBuild) {
    & $mavenCommand -B -DskipTests package
    if ($LASTEXITCODE -ne 0) {
        throw 'Maven packaging failed; no running services were stopped.'
    }
}

$services = @(
    [pscustomobject]@{
        Module = 'eureka-server'; Port = 8761; MainClass = 'com.healthconnect.eureka.EurekaServerApplication'
        RegistryName = $null; HealthPath = '/actuator/health'
    },
    [pscustomobject]@{
        Module = 'auth-service'; Port = 8086; MainClass = 'com.healthconnect.auth.AuthServiceApplication'
        RegistryName = 'AUTH-SERVICE'; HealthPath = '/actuator/health'
    },
    [pscustomobject]@{
        Module = 'patient-service'; Port = 8082; MainClass = 'com.healthconnect.patient.PatientServiceApplication'
        RegistryName = 'PATIENT-SERVICE'; HealthPath = '/actuator/health'
    },
    [pscustomobject]@{
        Module = 'practitioner-service'; Port = 8083; MainClass = 'com.healthconnect.practitioner.PractitionerServiceApplication'
        RegistryName = 'PRACTITIONER-SERVICE'; HealthPath = '/actuator/health'
    },
    [pscustomobject]@{
        Module = 'appointment-service'; Port = 8084; MainClass = 'com.healthconnect.appointment.AppointmentServiceApplication'
        RegistryName = 'APPOINTMENT-SERVICE'; HealthPath = '/actuator/health'
    },
    [pscustomobject]@{
        Module = 'prescription-service'; Port = 8085; MainClass = 'com.healthconnect.prescription.PrescriptionServiceApplication'
        RegistryName = 'PRESCRIPTION-SERVICE'; HealthPath = '/actuator/health'
    },
    [pscustomobject]@{
        Module = 'api-gateway'; Port = 8080; MainClass = 'com.healthconnect.gateway.ApiGatewayApplication'
        RegistryName = 'API-GATEWAY'; HealthPath = '/actuator/health'
    }
)

$businessModules = @(
    'auth-service',
    'patient-service',
    'practitioner-service',
    'appointment-service',
    'prescription-service'
)
$managedServices = if ($BusinessServicesOnly) {
    @($services | Where-Object { $businessModules -contains $_.Module })
} else {
    $services
}
$restartableServices = @($managedServices | Where-Object { $_.Module -ne 'eureka-server' })
if ($UseReview2Artifacts) {
    foreach ($service in $managedServices) {
        $review2Jar = Join-Path $projectRoot (
            $service.Module + '\target\' + $service.Module + '-0.0.1-SNAPSHOT-review2.jar')
        if (-not (Test-BootJar -Path $review2Jar -StartClass $service.MainClass)) {
            throw "Review 2 JAR is missing or invalid for $($service.Module); no process was stopped."
        }
    }
}
$existingProcesses = @()
foreach ($service in $services) {
    $process = Get-ListenerProcess -Port $service.Port
    if ($process) {
        if (-not (Test-ExpectedProcess -Process $process -Service $service)) {
            throw "Port $($service.Port) is held by an unrecognized process. No process was stopped."
        }
        if ($Restart -and ($restartableServices.Module -contains $service.Module)) {
            $existingProcesses += [pscustomobject]@{ Service = $service; Process = $process }
        }
    }
}

foreach ($entry in $existingProcesses) {
    Stop-Process -Id ([int]$entry.Process.ProcessId) -ErrorAction Stop
    $deadline = (Get-Date).AddSeconds(20)
    while ((Get-Process -Id ([int]$entry.Process.ProcessId) -ErrorAction SilentlyContinue) `
            -and (Get-Date) -lt $deadline) {
        Start-Sleep -Milliseconds 500
    }
    if (Get-Process -Id ([int]$entry.Process.ProcessId) -ErrorAction SilentlyContinue) {
        throw "$($entry.Service.Module) did not stop; remaining services were not restarted."
    }
}

$logDirectory = Join-Path $env:LOCALAPPDATA 'HealthConnect\logs'
New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
$failedServices = @()
foreach ($service in $managedServices) {
    try {
        $process = Get-ListenerProcess -Port $service.Port
        $startedProcess = $null
        if (-not $process) {
            $jarSuffix = if ($UseReview2Artifacts) { '-review2' } else { '' }
            $jar = Join-Path $projectRoot (
                $service.Module + '\target\' + $service.Module + '-0.0.1-SNAPSHOT' + $jarSuffix + '.jar')
            if (-not (Test-Path -LiteralPath $jar)) {
                throw "Packaged application JAR not found for $($service.Module)."
            }
            $stdout = Join-Path $logDirectory ($service.Module + '.out.log')
            $stderr = Join-Path $logDirectory ($service.Module + '.err.log')
            $arguments = '-jar "' + $jar + '"'
            $started = Start-Process -FilePath $javaCommand -ArgumentList $arguments `
                -WorkingDirectory $projectRoot -PassThru `
                -RedirectStandardOutput $stdout -RedirectStandardError $stderr
            $processId = $started.Id
            $startedProcess = $started
        } else {
            $processId = $process.ProcessId
        }

        $healthUrl = "http://127.0.0.1:$($service.Port)$($service.HealthPath)"
        Wait-ForHealth -Service $service -HealthUrl $healthUrl -Process $startedProcess
        Write-Host ("{0}: healthy on port {1} (PID {2})" -f $service.Module,$service.Port,$processId)
    } catch {
        $failedServices += $service.Module
        Write-Warning ("{0} startup/health check failed: {1}" -f $service.Module,$_.Exception.Message)
        Write-Warning ("Check logs under {0}; secret values are not written by this script." -f $logDirectory)
    }
}

$expectedRegistrations = @($managedServices | Where-Object { $_.RegistryName } | ForEach-Object { $_.RegistryName })
$deadline = (Get-Date).AddSeconds(60)
$registeredNames = @()
do {
    try {
        $registry = Invoke-RestMethod -Uri 'http://127.0.0.1:8761/eureka/apps' `
            -Headers @{ Accept = 'application/json' } -TimeoutSec 5 -ErrorAction Stop
        $registeredNames = @(
            foreach ($application in @($registry.applications.application)) {
                foreach ($instance in @($application.instance)) {
                    if ($instance.status -eq 'UP') {
                        [string]$application.name
                    }
                }
            }
        )
    } catch {
        $registeredNames = @()
    }
    $missingRegistrations = @($expectedRegistrations | Where-Object { $registeredNames -notcontains $_ })
    if ($missingRegistrations.Count -eq 0) {
        break
    }
    Start-Sleep -Seconds 2
} while ((Get-Date) -lt $deadline)

if ($missingRegistrations.Count -gt 0) {
    Write-Warning ('Not UP in Eureka: ' + ($missingRegistrations -join ', '))
    $failedServices += $missingRegistrations
} else {
    Write-Host ('Eureka registrations UP: ' + ($expectedRegistrations -join ', '))
}

if ($failedServices.Count -gt 0) {
    throw ('Startup/verification incomplete for: ' + (($failedServices | Select-Object -Unique) -join ', '))
}

Write-Host 'Eureka dashboard: http://localhost:8761/'
Write-Host 'API Gateway: http://localhost:8080/'
