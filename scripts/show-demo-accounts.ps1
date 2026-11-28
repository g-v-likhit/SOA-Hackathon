[CmdletBinding()]
param(
    [switch]$Reveal
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Security
$vaultPath = Join-Path $env:LOCALAPPDATA 'HealthConnect\review2-demo-accounts.dpapi'
if (-not (Test-Path -LiteralPath $vaultPath)) {
    throw 'No local Review 2 demo credential vault was found. Run scripts\provision-demo-accounts.ps1 first.'
}

$entropy = [Text.Encoding]::UTF8.GetBytes('HealthConnect.Review2.DemoAccounts.v1')
$encrypted = [IO.File]::ReadAllBytes($vaultPath)
$jsonBytes = $null
try {
    $jsonBytes = [System.Security.Cryptography.ProtectedData]::Unprotect(
        $encrypted,
        $entropy,
        [System.Security.Cryptography.DataProtectionScope]::CurrentUser)
    $accounts = [Text.Encoding]::UTF8.GetString($jsonBytes) | ConvertFrom-Json
    Write-Host "Synthetic ADMIN email: $($accounts.adminEmail)"
    Write-Host "Synthetic PRACTITIONER email: $($accounts.practitionerEmail)"
    if ($Reveal) {
        Write-Host "Synthetic ADMIN password: $($accounts.adminPassword)"
        Write-Host "Synthetic PRACTITIONER password: $($accounts.practitionerPassword)"
    } else {
        Write-Host 'Passwords remain hidden. Use -Reveal only in a private local PowerShell window.'
    }
} finally {
    [Array]::Clear($entropy, 0, $entropy.Length)
    [Array]::Clear($encrypted, 0, $encrypted.Length)
    if ($jsonBytes) { [Array]::Clear($jsonBytes, 0, $jsonBytes.Length) }
}
