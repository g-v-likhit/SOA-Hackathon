[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$originalLocation = Get-Location

function Resolve-MavenCommand {
    if ($env:MAVEN_HOME) {
        $candidate = Join-Path $env:MAVEN_HOME 'bin\mvn.cmd'
        if (Test-Path -LiteralPath $candidate) { return (Resolve-Path -LiteralPath $candidate).Path }
    }

    $pathCommand = Get-Command mvn.cmd -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($pathCommand) { return $pathCommand.Source }

    $wrapperCache = Join-Path $env:USERPROFILE '.m2\wrapper\dists'
    if (Test-Path -LiteralPath $wrapperCache) {
        $cachedCommand = Get-ChildItem -Path $wrapperCache -Filter 'mvn.cmd' -File -Recurse `
                -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending |
            Select-Object -First 1
        if ($cachedCommand) { return $cachedCommand.FullName }
    }
    throw 'Maven was not found. Install Maven or set MAVEN_HOME to its installation directory.'
}

try {
    Set-Location -LiteralPath $projectRoot
    $mavenCommand = Resolve-MavenCommand
    & $mavenCommand -B test
    if ($LASTEXITCODE -ne 0) { throw 'The Maven test suite failed.' }
} finally {
    Set-Location -LiteralPath $originalLocation
}
