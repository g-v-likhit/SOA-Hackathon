[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$previous = @{
    DB_USERNAME = $env:DB_USERNAME
    DB_PASSWORD = $env:DB_PASSWORD
    JWT_SECRET = $env:JWT_SECRET
}

$existingJwtSecret = if ($env:JWT_SECRET) { $env:JWT_SECRET } else {
    [Environment]::GetEnvironmentVariable('JWT_SECRET', 'User')
}
if (-not $existingJwtSecret) {
    throw 'The existing user JWT_SECRET is unavailable. No secret will be generated or rotated.'
}

try {
    $env:JWT_SECRET = $existingJwtSecret
    & (Join-Path $root 'scripts\start-backend.ps1') `
        -SkipBuild -Restart -UseReview2Artifacts -BusinessServicesOnly
    if (-not $?) {
        throw 'Business services did not all restart successfully from the suffixed Review 2 JARs.'
    }

    & (Join-Path $root 'scripts\start-practitioner-replica.ps1') -Port 8087
    if (-not $?) {
        throw 'The Practitioner replica did not start successfully.'
    }
} finally {
    $env:DB_USERNAME = $previous.DB_USERNAME
    $env:DB_PASSWORD = $previous.DB_PASSWORD
    $env:JWT_SECRET = $previous.JWT_SECRET
}
