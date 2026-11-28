[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$authModule = Join-Path $projectRoot 'auth-service'
$authJar = Join-Path $authModule 'target\auth-service-0.0.1-SNAPSHOT.jar'
$authHealthUrl = 'http://127.0.0.1:8086/actuator/health'
$vaultPath = Join-Path $env:LOCALAPPDATA 'HealthConnect\review2-demo-accounts.dpapi'
$originalEnvironment = @{
    DB_USERNAME = $env:DB_USERNAME
    DB_PASSWORD = $env:DB_PASSWORD
    JWT_SECRET = $env:JWT_SECRET
    JWT_ISSUER = $env:JWT_ISSUER
    PGPASSWORD = $env:PGPASSWORD
}

function Resolve-MavenCommand {
    if ($env:MAVEN_HOME) {
        $candidate = Join-Path $env:MAVEN_HOME 'bin\mvn.cmd'
        if (Test-Path -LiteralPath $candidate) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }

    $userMavenHome = [Environment]::GetEnvironmentVariable('MAVEN_HOME', 'User')
    if ($userMavenHome) {
        $candidate = Join-Path $userMavenHome 'bin\mvn.cmd'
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

    throw 'Maven was not found. Set MAVEN_HOME or install Maven before continuing.'
}

function Resolve-JavaCommand {
    $javaHome = if ($env:JAVA_HOME) {
        $env:JAVA_HOME
    } else {
        [Environment]::GetEnvironmentVariable('JAVA_HOME', 'User')
    }
    if ($javaHome -and (Test-Path -LiteralPath (Join-Path $javaHome 'bin\java.exe'))) {
        return (Resolve-Path -LiteralPath (Join-Path $javaHome 'bin\java.exe')).Path
    }

    $runningJava = Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" `
        -ErrorAction SilentlyContinue |
        Where-Object { $_.ExecutablePath -and $_.ExecutablePath -match '\\jdk[^\\]*\\bin\\java\.exe$' } |
        Select-Object -First 1
    if ($runningJava) {
        return $runningJava.ExecutablePath
    }

    $javaCommand = Get-Command java.exe -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($javaCommand) {
        return $javaCommand.Source
    }

    throw 'Java 21 was not found. Set JAVA_HOME to the existing Java 21 JDK.'
}

function Get-AuthListenerProcess {
    $listener = Get-NetTCPConnection -State Listen -LocalPort 8086 -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if (-not $listener) {
        return $null
    }
    return Get-CimInstance Win32_Process -Filter "ProcessId = $($listener.OwningProcess)" `
        -ErrorAction SilentlyContinue
}

function Test-BootJar {
    param([Parameter(Mandatory = $true)][string]$Path)

    if (-not (Test-Path -LiteralPath $Path)) {
        return $false
    }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = $null
    try {
        $archive = [IO.Compression.ZipFile]::OpenRead($Path)
        $manifestEntry = $archive.GetEntry('META-INF/MANIFEST.MF')
        if (-not $manifestEntry) {
            return $false
        }
        $reader = New-Object IO.StreamReader($manifestEntry.Open())
        try {
            $manifest = $reader.ReadToEnd()
        } finally {
            $reader.Dispose()
        }
        return (($manifest -match '(?m)^Main-Class: org\.springframework\.boot\.loader\.') -and
            ($manifest -match '(?m)^Start-Class: com\.healthconnect\.auth\.AuthServiceApplication\r?$'))
    } catch {
        return $false
    } finally {
        if ($archive) {
            $archive.Dispose()
        }
    }
}

function Start-AuthProcess {
    param([Parameter(Mandatory = $true)][string]$JarPath)

    $logDirectory = Join-Path $env:LOCALAPPDATA 'HealthConnect\logs'
    New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
    $stdout = Join-Path $logDirectory 'auth-service.out.log'
    $stderr = Join-Path $logDirectory 'auth-service.err.log'
    return Start-Process -FilePath $script:javaCommand -ArgumentList ('-jar "' + $JarPath + '"') `
        -WorkingDirectory $script:projectRoot -PassThru -WindowStyle Hidden `
        -RedirectStandardOutput $stdout -RedirectStandardError $stderr
}

function Wait-ForAuthHealth {
    param(
        [Parameter(Mandatory = $true)][System.Diagnostics.Process]$Process,
        [Parameter(Mandatory = $true)][int]$TimeoutSeconds
    )

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    $lastError = 'No successful health response was received.'
    do {
        if ($Process.HasExited) {
            return "Auth process exited with code $($Process.ExitCode)."
        }
        try {
            $response = Invoke-WebRequest -Uri $script:authHealthUrl -UseBasicParsing `
                -TimeoutSec 3 -ErrorAction Stop
            if ([int]$response.StatusCode -eq 200) {
                return $null
            }
            $lastError = "Health endpoint returned HTTP $($response.StatusCode)."
        } catch {
            $lastError = $_.Exception.Message
        }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)

    return $lastError
}

$javaCommand = Resolve-JavaCommand
$script:javaCommand = $javaCommand
$script:projectRoot = $projectRoot
$script:authHealthUrl = $authHealthUrl
$mavenCommand = Resolve-MavenCommand
$script:authJar = $authJar

$env:JAVA_HOME = Split-Path -Parent (Split-Path -Parent $javaCommand)
$mavenHome = Split-Path -Parent (Split-Path -Parent $mavenCommand)
$env:MAVEN_HOME = $mavenHome

$jwtSecret = if ($env:JWT_SECRET) {
    $env:JWT_SECRET
} else {
    [Environment]::GetEnvironmentVariable('JWT_SECRET', 'User')
}
if (-not $jwtSecret) {
    throw 'JWT_SECRET is unavailable. Run scripts\start-backend.ps1 first; the existing key will not be rotated.'
}
try {
    $decodedSecret = [Convert]::FromBase64String($jwtSecret)
    if ($decodedSecret.Length -lt 32) {
        throw 'JWT secret is too short.'
    }
    [Array]::Clear($decodedSecret, 0, $decodedSecret.Length)
} catch {
    throw 'JWT_SECRET must be valid Base64 encoding of at least 32 bytes.'
}
$jwtIssuer = if ($env:JWT_ISSUER) {
    $env:JWT_ISSUER
} else {
    [Environment]::GetEnvironmentVariable('JWT_ISSUER', 'User')
}
if (-not $jwtIssuer) {
    $jwtIssuer = 'healthconnect-auth'
}

if ($env:DB_URL -or [Environment]::GetEnvironmentVariable('DB_URL', 'User')) {
    throw 'Remove DB_URL; Auth must use its service-owned local healthconnect_auth database.'
}
if (Test-Path -LiteralPath $vaultPath) {
    throw 'A demo credential vault already exists. Existing accounts will not be modified.'
}
if (-not (Test-Path -LiteralPath $authJar)) {
    throw 'The existing Auth JAR was not found; no service was stopped.'
}

$dbUsername = if ($env:DB_USERNAME) {
    $env:DB_USERNAME
} else {
    [Environment]::GetEnvironmentVariable('DB_USERNAME', 'User')
}
$dbPassword = if ($env:DB_PASSWORD) {
    $env:DB_PASSWORD
} else {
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
    throw 'PostgreSQL credentials are required; Auth remains untouched.'
}

$psql = Get-Command psql.exe -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $psql) {
    $psqlPath = 'C:\Program Files\PostgreSQL\18\bin\psql.exe'
    if (Test-Path -LiteralPath $psqlPath) {
        $psql = [pscustomobject]@{ Source = $psqlPath }
    }
}
if (-not $psql) {
    throw 'psql.exe is required to validate credentials before stopping Auth.'
}

$env:PGPASSWORD = $dbPassword
$probeOutput = & $psql.Source -h 127.0.0.1 -p 5432 -U $dbUsername `
    -d healthconnect_auth -v ON_ERROR_STOP=1 -At -c 'SELECT 1' 2>$null
$probeExitCode = $LASTEXITCODE
Remove-Item Env:\PGPASSWORD -ErrorAction SilentlyContinue
if ($probeExitCode -ne 0 -or ($probeOutput -join '').Trim() -ne '1') {
    throw 'PostgreSQL credential check failed; Auth remains untouched.'
}

$authProcess = Get-AuthListenerProcess
if ($authProcess) {
    if (-not $authProcess.CommandLine -or
        $authProcess.CommandLine.IndexOf($authJar, [StringComparison]::OrdinalIgnoreCase) -lt 0) {
        throw 'Port 8086 is not owned by the expected Auth JAR; no process was stopped.'
    }
    try {
        $health = Invoke-WebRequest -Uri $authHealthUrl -UseBasicParsing -TimeoutSec 5 -ErrorAction Stop
        if ([int]$health.StatusCode -ne 200) {
            throw 'The existing Auth health endpoint did not return HTTP 200.'
        }
    } catch {
        throw 'The current Auth process could not be verified healthy; no process was stopped.'
    }
    if (-not (Test-BootJar -Path $authJar)) {
        throw 'The running Auth JAR is not a valid executable backup; no process was stopped.'
    }
}

$backupDirectory = Join-Path $env:LOCALAPPDATA 'HealthConnect\logs'
New-Item -ItemType Directory -Path $backupDirectory -Force | Out-Null
$backupJar = $null
if (Test-BootJar -Path $authJar) {
    $backupJar = Join-Path $backupDirectory (
        'auth-service-before-rebuild-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '.jar')
    Copy-Item -LiteralPath $authJar -Destination $backupJar
}

$stoppedProcessId = $null
$startedProcess = $null
$provisioningError = $null
try {
    if ($authProcess) {
        $stoppedProcessId = [int]$authProcess.ProcessId
        Stop-Process -Id $stoppedProcessId -ErrorAction Stop
        $deadline = (Get-Date).AddSeconds(20)
        while ((Get-Process -Id $stoppedProcessId -ErrorAction SilentlyContinue) -and
            (Get-Date) -lt $deadline) {
            Start-Sleep -Milliseconds 500
        }
        if (Get-Process -Id $stoppedProcessId -ErrorAction SilentlyContinue) {
            throw 'Auth did not stop; no other service was touched.'
        }
    }

    & $mavenCommand -B -pl auth-service -am -DskipTests package
    if ($LASTEXITCODE -ne 0) {
        throw 'Auth and security-common packaging failed.'
    }

    $env:DB_USERNAME = $dbUsername
    $env:DB_PASSWORD = $dbPassword
    $env:JWT_SECRET = $jwtSecret
    $env:JWT_ISSUER = $jwtIssuer
    try {
        & (Join-Path $PSScriptRoot 'provision-demo-accounts.ps1')
        if (-not (Test-Path -LiteralPath $vaultPath)) {
            throw 'Demo provisioning completed without creating the expected DPAPI vault.'
        }
    } catch {
        $provisioningError = $_.Exception.Message
    }

    $startedProcess = Start-AuthProcess -JarPath $authJar
    $healthError = Wait-ForAuthHealth -Process $startedProcess -TimeoutSeconds 90
    if ($healthError) {
        throw "Rebuilt Auth did not become healthy: $healthError"
    }

    $registered = $false
    $registrationDeadline = (Get-Date).AddSeconds(60)
    do {
        try {
            $registry = Invoke-RestMethod -Uri 'http://127.0.0.1:8761/eureka/apps/AUTH-SERVICE' `
                -Headers @{ Accept = 'application/json' } -TimeoutSec 5 -ErrorAction Stop
            $instances = @($registry.application.instance)
            if (@($instances | Where-Object { $_.status -eq 'UP' }).Count -gt 0) {
                $registered = $true
                break
            }
        } catch {
            $registered = $false
        }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $registrationDeadline)

    Write-Host "Auth Service healthy on port 8086 (PID $($startedProcess.Id))."
    if ($registered) {
        Write-Host 'Auth Service is registered UP with Eureka.'
    } else {
        Write-Warning 'Auth is healthy, but Eureka registration was not confirmed.'
    }
    if ($backupJar) {
        Write-Host "Previous JAR backup retained at: $backupJar"
    } else {
        Write-Host 'No valid previous executable JAR existed; the rebuilt Auth JAR was retained.'
    }
    Write-Host 'Demo passwords are stored in the current-user DPAPI vault; reveal them locally with scripts\show-demo-accounts.ps1 -Reveal.'
    if ($provisioningError) {
        Write-Warning "Demo provisioning failed: $provisioningError"
        Write-Warning 'The rebuilt Auth JAR was kept; Auth health and Eureka recovery were checked independently.'
    }
} catch {
    $failureMessage = $_.Exception.Message
    $listenerAfterFailure = Get-AuthListenerProcess
    if ($listenerAfterFailure -and
        (-not $startedProcess -or [int]$listenerAfterFailure.ProcessId -ne [int]$startedProcess.Id)) {
        throw "$failureMessage. Port 8086 is occupied by an unexpected process; recovery did not touch it."
    }
    if ($listenerAfterFailure -and $startedProcess -and
        [int]$listenerAfterFailure.ProcessId -eq [int]$startedProcess.Id) {
        Stop-Process -Id ([int]$startedProcess.Id) -ErrorAction SilentlyContinue
        Start-Sleep -Seconds 2
    }

    if ($stoppedProcessId -or $startedProcess) {
        if (-not $backupJar) {
            throw "$failureMessage. No valid previous executable JAR backup exists for recovery."
        }
        Copy-Item -LiteralPath $backupJar -Destination $authJar -Force
        $restoredListener = Get-AuthListenerProcess
        if (-not $restoredListener) {
            $restoredProcess = Start-AuthProcess -JarPath $authJar
            $restoreError = Wait-ForAuthHealth -Process $restoredProcess -TimeoutSeconds 90
            if ($restoreError) {
                throw "$failureMessage. Previous Auth JAR was restored, but Auth health recovery failed: $restoreError"
            }
            Write-Warning 'The previous Auth JAR was restored and Auth is healthy.'
        }
    }
    throw $failureMessage
} finally {
    foreach ($name in $originalEnvironment.Keys) {
        if ($null -eq $originalEnvironment[$name]) {
            Remove-Item ("Env:\" + $name) -ErrorAction SilentlyContinue
        } else {
            Set-Item ("Env:\" + $name) $originalEnvironment[$name]
        }
    }
    $dbPassword = $null
    $jwtSecret = $null
}
