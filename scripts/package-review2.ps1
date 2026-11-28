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

function Test-BootJar {
    param([string]$Path, [string]$StartClass)
    if (-not (Test-Path -LiteralPath $Path)) { return $false }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = $null
    try {
        $archive = [IO.Compression.ZipFile]::OpenRead($Path)
        $manifestEntry = $archive.GetEntry('META-INF/MANIFEST.MF')
        $classEntry = $archive.GetEntry('BOOT-INF/classes/' + $StartClass.Replace('.', '/') + '.class')
        $libraryEntry = $archive.Entries |
            Where-Object { $_.FullName.StartsWith('BOOT-INF/lib/', [StringComparison]::Ordinal) } |
            Select-Object -First 1
        if (-not $manifestEntry -or -not $classEntry -or -not $libraryEntry) { return $false }
        $reader = New-Object IO.StreamReader($manifestEntry.Open())
        try { $manifest = $reader.ReadToEnd() -replace "`r?`n ", '' } finally { $reader.Dispose() }
        return ($manifest -match '(?m)^Main-Class: org\.springframework\.boot\.loader\.') `
            -and ($manifest -match ('(?m)^Start-Class: ' + [regex]::Escape($StartClass) + '\r?$'))
    } catch {
        return $false
    } finally {
        if ($archive) { $archive.Dispose() }
    }
}

$mainClasses = [ordered]@{
    'auth-service' = 'com.healthconnect.auth.AuthServiceApplication'
    'patient-service' = 'com.healthconnect.patient.PatientServiceApplication'
    'practitioner-service' = 'com.healthconnect.practitioner.PractitionerServiceApplication'
    'appointment-service' = 'com.healthconnect.appointment.AppointmentServiceApplication'
    'prescription-service' = 'com.healthconnect.prescription.PrescriptionServiceApplication'
}
$originalArtifacts = @{}
foreach ($module in $mainClasses.Keys) {
    $original = Join-Path $projectRoot "$module\target\$module-0.0.1-SNAPSHOT.jar"
    if (Test-Path -LiteralPath $original) {
        $item = Get-Item -LiteralPath $original
        $originalArtifacts[$module] = "$($item.Length)|$($item.LastWriteTimeUtc.Ticks)"
    }
}

try {
    Set-Location -LiteralPath $projectRoot
    $env:JAVA_HOME = if ($env:JAVA_HOME) { $env:JAVA_HOME } else {
        [Environment]::GetEnvironmentVariable('JAVA_HOME', 'User')
    }
    if (-not $env:JAVA_HOME -or -not (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\java.exe'))) {
        throw 'Set JAVA_HOME to the configured Java 21 JDK before packaging.'
    }
    $mavenCommand = Resolve-MavenCommand
    $buildArguments = @('-B', '-Dhealthconnect.build.name.suffix=-review2', '-DskipTests', 'package')
    & $mavenCommand @buildArguments
    if ($LASTEXITCODE -ne 0) { throw 'Review 2 packaging failed; existing service JARs were not replaced.' }

    foreach ($module in $mainClasses.Keys) {
        $review2Jar = Join-Path $projectRoot "$module\target\$module-0.0.1-SNAPSHOT-review2.jar"
        if (-not (Test-BootJar -Path $review2Jar -StartClass $mainClasses[$module])) {
            throw "Review 2 JAR validation failed for $module."
        }
        $original = Join-Path $projectRoot "$module\target\$module-0.0.1-SNAPSHOT.jar"
        if ($originalArtifacts.ContainsKey($module)) {
            $item = Get-Item -LiteralPath $original
            if ("$($item.Length)|$($item.LastWriteTimeUtc.Ticks)" -ne $originalArtifacts[$module]) {
                throw "The original $module JAR changed unexpectedly."
            }
        }
        Write-Host "$module Review 2 executable JAR validated; original JAR preserved."
    }
} finally {
    Set-Location -LiteralPath $originalLocation
}
