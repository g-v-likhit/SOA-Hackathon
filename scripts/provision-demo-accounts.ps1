[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$authJar = Join-Path $projectRoot 'auth-service\target\auth-service-0.0.1-SNAPSHOT.jar'
if (-not (Test-Path -LiteralPath $authJar)) {
    throw 'Build auth-service first with the Maven package command in README.md.'
}

$javaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else {
    [Environment]::GetEnvironmentVariable('JAVA_HOME', 'User')
}
if (-not $javaHome) {
    throw 'Set JAVA_HOME to a Java 21 JDK before provisioning local demo accounts.'
}
$java = Join-Path $javaHome 'bin\java.exe'
if (-not (Test-Path -LiteralPath $java)) {
    throw 'The configured Java executable was not found.'
}

$jwtSecret = if ($env:JWT_SECRET) { $env:JWT_SECRET } else {
    [Environment]::GetEnvironmentVariable('JWT_SECRET', 'User')
}
if (-not $jwtSecret) {
    throw 'JWT_SECRET is unavailable. Run scripts\start-backend.ps1 first to create the local key.'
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

if ($env:DB_URL) {
    throw 'Remove DB_URL; demo provisioning is restricted to the service-owned local auth database.'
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

$vaultDirectory = Join-Path $env:LOCALAPPDATA 'HealthConnect'
$vaultPath = Join-Path $vaultDirectory 'review2-demo-accounts.dpapi'
if (Test-Path -LiteralPath $vaultPath) {
    throw 'A local demo credential vault already exists. Use scripts\show-demo-accounts.ps1; existing accounts will not be changed.'
}
New-Item -ItemType Directory -Path $vaultDirectory -Force | Out-Null
$temporaryVaultPath = Join-Path $vaultDirectory ('review2-demo-accounts.' + [Guid]::NewGuid().ToString('N') + '.tmp')

$alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'
function New-DemoPassword {
    $bytes = New-Object byte[] 40
    $characters = New-Object char[] 32
    $generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $generator.GetBytes($bytes)
        for ($index = 0; $index -lt $characters.Length; $index++) {
            $characters[$index] = $alphabet[[int]$bytes[$index] % $alphabet.Length]
        }
        return -join $characters
    } finally {
        $generator.Dispose()
        [Array]::Clear($bytes, 0, $bytes.Length)
        [Array]::Clear($characters, 0, $characters.Length)
    }
}

$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$accounts = [ordered]@{
    adminEmail = "review2-admin-$suffix@example.test"
    adminPassword = New-DemoPassword
    practitionerEmail = "review2-practitioner-$suffix@example.test"
    practitionerPassword = New-DemoPassword
}
$jsonBytes = [Text.Encoding]::UTF8.GetBytes(($accounts | ConvertTo-Json -Compress))
$entropy = [Text.Encoding]::UTF8.GetBytes('HealthConnect.Review2.DemoAccounts.v1')
Add-Type -AssemblyName System.Security
try {
    $encrypted = [System.Security.Cryptography.ProtectedData]::Protect(
        $jsonBytes,
        $entropy,
        [System.Security.Cryptography.DataProtectionScope]::CurrentUser)
    [IO.File]::WriteAllBytes($temporaryVaultPath, $encrypted)

    $startInfo = New-Object System.Diagnostics.ProcessStartInfo
    $startInfo.FileName = $java
    $startInfo.Arguments = '-jar "' + $authJar + '" --spring.profiles.active=local-demo-provisioning --spring.main.web-application-type=none --eureka.client.enabled=false --spring.cloud.discovery.enabled=false --spring.cloud.service-registry.auto-registration.enabled=false'
    $startInfo.WorkingDirectory = $projectRoot
    $startInfo.UseShellExecute = $false
    $startInfo.CreateNoWindow = $true
    $startInfo.RedirectStandardOutput = $true
    $startInfo.RedirectStandardError = $true
    $startInfo.EnvironmentVariables['JWT_SECRET'] = $jwtSecret
    $startInfo.EnvironmentVariables['JWT_ISSUER'] = if ($env:JWT_ISSUER) { $env:JWT_ISSUER } else { 'healthconnect-auth' }
    $startInfo.EnvironmentVariables['DB_USERNAME'] = $dbUsername
    $startInfo.EnvironmentVariables['DB_PASSWORD'] = $dbPassword
    $startInfo.EnvironmentVariables['HC_DEMO_PROVISIONING_ENABLED'] = 'true'
    $startInfo.EnvironmentVariables['HC_DEMO_ADMIN_EMAIL'] = $accounts.adminEmail
    $startInfo.EnvironmentVariables['HC_DEMO_ADMIN_PASSWORD'] = $accounts.adminPassword
    $startInfo.EnvironmentVariables['HC_DEMO_PRACTITIONER_EMAIL'] = $accounts.practitionerEmail
    $startInfo.EnvironmentVariables['HC_DEMO_PRACTITIONER_PASSWORD'] = $accounts.practitionerPassword

    $process = New-Object System.Diagnostics.Process
    $process.StartInfo = $startInfo
    [void]$process.Start()
    $standardOutput = $process.StandardOutput.ReadToEndAsync()
    $standardError = $process.StandardError.ReadToEndAsync()
    $process.WaitForExit()
    $output = $standardOutput.GetAwaiter().GetResult()
    $errors = $standardError.GetAwaiter().GetResult()

    $logDirectory = Join-Path $vaultDirectory 'logs'
    New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
    $logPath = Join-Path $logDirectory 'demo-account-provisioning.log'
    [IO.File]::WriteAllText($logPath, $output + [Environment]::NewLine + $errors)
    if ($process.ExitCode -ne 0 -or $output -notmatch 'Provisioned synthetic ADMIN and PRACTITIONER accounts') {
        throw "Demo-account provisioning did not complete successfully. Check the local log at $logPath."
    }

    [IO.File]::Move($temporaryVaultPath, $vaultPath)
    Write-Host "Created synthetic ADMIN account: $($accounts.adminEmail)"
    Write-Host "Created synthetic PRACTITIONER account: $($accounts.practitionerEmail)"
    Write-Host 'Passwords are encrypted with Windows DPAPI for this Windows user.'
    Write-Host 'Run scripts\show-demo-accounts.ps1 -Reveal in a local PowerShell window to display them.'
} catch {
    if (Test-Path -LiteralPath $temporaryVaultPath) {
        Remove-Item -LiteralPath $temporaryVaultPath -Force
    }
    throw
} finally {
    if ($jsonBytes) { [Array]::Clear($jsonBytes, 0, $jsonBytes.Length) }
    if ($entropy) { [Array]::Clear($entropy, 0, $entropy.Length) }
    if ($encrypted) { [Array]::Clear($encrypted, 0, $encrypted.Length) }
    $accounts.adminPassword = $null
    $accounts.practitionerPassword = $null
    $jwtSecret = $null
    $dbPassword = $null
}
