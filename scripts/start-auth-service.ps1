[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$authJar = Join-Path $projectRoot 'auth-service\target\auth-service-0.0.1-SNAPSHOT.jar'
$authHealthUrl = 'http://127.0.0.1:8086/actuator/health'
$authLoginUrl = 'http://127.0.0.1:8086/auth/login'
$authVerifyUrl = 'http://127.0.0.1:8086/auth/verify'
$originalEnvironment = @{
    DB_USERNAME = $env:DB_USERNAME
    DB_PASSWORD = $env:DB_PASSWORD
    DB_URL = $env:DB_URL
    JWT_SECRET = $env:JWT_SECRET
    JWT_ISSUER = $env:JWT_ISSUER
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

    $javaCommand = Get-Command java.exe -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($javaCommand) {
        return $javaCommand.Source
    }

    throw 'Java 21 was not found. Set JAVA_HOME to the existing Java 21 JDK.'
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
        return ($manifest -match '(?m)^Main-Class: org\.springframework\.boot\.loader\.') `
            -and ($manifest -match '(?m)^Start-Class: com\.healthconnect\.auth\.AuthServiceApplication\r?$')
    } catch {
        return $false
    } finally {
        if ($archive) {
            $archive.Dispose()
        }
    }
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

function Get-PlainTextPassword {
    param([Parameter(Mandatory = $true)][string]$Prompt)

    $securePassword = Read-Host $Prompt -AsSecureString
    $passwordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
    try {
        return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPointer)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer)
        $securePassword.Dispose()
    }
}

$javaCommand = Resolve-JavaCommand
$script:authHealthUrl = $authHealthUrl
if (-not (Test-BootJar -Path $authJar)) {
    throw 'The Auth JAR is not an executable Spring Boot archive. No process was started.'
}

$listenerProcess = Get-AuthListenerProcess
if ($listenerProcess) {
    if (-not $listenerProcess.CommandLine -or
        $listenerProcess.CommandLine.IndexOf($authJar, [StringComparison]::OrdinalIgnoreCase) -lt 0) {
        throw 'Port 8086 is occupied by an unrecognized process; it was not changed.'
    }
    try {
        $health = Invoke-WebRequest -Uri $authHealthUrl -UseBasicParsing -TimeoutSec 5 -ErrorAction Stop
        if ([int]$health.StatusCode -ne 200) {
            throw 'Health endpoint did not return HTTP 200.'
        }
    } catch {
        throw 'The existing Auth process is not healthy. It was not stopped; inspect its local logs.'
    }
    Write-Host "Auth is already healthy on port 8086 (PID $($listenerProcess.ProcessId)); no restart performed."
} else {
    $jwtSecret = if ($env:JWT_SECRET) {
        $env:JWT_SECRET
    } else {
        [Environment]::GetEnvironmentVariable('JWT_SECRET', 'User')
    }
    if (-not $jwtSecret) {
        throw 'JWT_SECRET is unavailable. The existing key is required; this script will not rotate it.'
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
        $dbPassword = Get-PlainTextPassword -Prompt 'PostgreSQL password'
    }
    if (-not $dbUsername -or -not $dbPassword) {
        throw 'PostgreSQL credentials are required; Auth was not started.'
    }

    if (-not $env:DB_URL) {
        $env:DB_URL = [Environment]::GetEnvironmentVariable('DB_URL', 'User')
    }
    if (-not $env:JWT_ISSUER) {
        $env:JWT_ISSUER = [Environment]::GetEnvironmentVariable('JWT_ISSUER', 'User')
    }
    if (-not $env:JWT_ISSUER) {
        $env:JWT_ISSUER = 'healthconnect-auth'
    }
    $env:DB_USERNAME = $dbUsername
    $env:DB_PASSWORD = $dbPassword
    $env:JWT_SECRET = $jwtSecret

    $logDirectory = Join-Path $env:LOCALAPPDATA 'HealthConnect\logs'
    New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
    $stdout = Join-Path $logDirectory 'auth-service.out.log'
    $stderr = Join-Path $logDirectory 'auth-service.err.log'
    $startedProcess = $null
    try {
        $startedProcess = Start-Process -FilePath $javaCommand `
            -ArgumentList ('-jar "' + $authJar + '"') -WorkingDirectory $projectRoot `
            -PassThru -WindowStyle Hidden -RedirectStandardOutput $stdout -RedirectStandardError $stderr
        $healthError = Wait-ForAuthHealth -Process $startedProcess -TimeoutSeconds 90
        if ($healthError) {
            throw "Auth did not become healthy on port 8086: $healthError. Check $stderr."
        }
        Write-Host "Auth health verified on port 8086 (PID $($startedProcess.Id))."
    } catch {
        if ($startedProcess -and -not $startedProcess.HasExited) {
            Stop-Process -Id $startedProcess.Id -ErrorAction SilentlyContinue
        }
        throw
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
}

$loginEmail = Read-Host 'Existing demo account email for login verification (press Enter to skip)'
if (-not $loginEmail) {
    Write-Warning 'Auth is healthy; login verification was skipped because no existing account was supplied.'
    return
}

$loginPassword = Get-PlainTextPassword -Prompt 'Existing demo account password'
$loginBody = @{ email = $loginEmail; password = $loginPassword } | ConvertTo-Json -Compress
$loginResponse = $null
$verificationResponse = $null
try {
    $loginResponse = Invoke-RestMethod -Uri $authLoginUrl -Method Post `
        -ContentType 'application/json' -Body $loginBody -TimeoutSec 15 -ErrorAction Stop
    if (-not $loginResponse.token) {
        throw 'The login response did not contain a token.'
    }

    $verificationResponse = Invoke-RestMethod -Uri $authVerifyUrl -Method Get `
        -Headers @{ Authorization = 'Bearer ' + $loginResponse.token } `
        -TimeoutSec 15 -ErrorAction Stop
    if (-not $verificationResponse.valid) {
        throw 'The Auth verification endpoint did not accept the returned token.'
    }

    $roles = @($verificationResponse.roles) -join ', '
    Write-Host "Login and JWT verification succeeded. Verified role(s): $roles"
} catch {
    $status = if ($_.Exception.Response -and $_.Exception.Response.StatusCode) {
        [int]$_.Exception.Response.StatusCode
    } else {
        'unavailable'
    }
    throw "Auth login/JWT verification failed (HTTP $status). Password and token values were not displayed."
} finally {
    $loginPassword = $null
    $loginBody = $null
    $loginResponse = $null
    $verificationResponse = $null
}
