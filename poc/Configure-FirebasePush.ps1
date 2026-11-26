param(
    [Parameter(Mandatory = $true)][string]$ServiceAccountPath,
    [string]$EnvironmentPath = ".env.poc"
)
$ErrorActionPreference = "Stop"
$credentialBytes = [System.IO.File]::ReadAllBytes((Resolve-Path -LiteralPath $ServiceAccountPath).Path)
$account = [System.Text.Encoding]::UTF8.GetString($credentialBytes) | ConvertFrom-Json
if ($account.type -ne "service_account" -or -not $account.project_id -or -not $account.private_key -or -not $account.client_email) {
    throw "Select the Firebase Admin service account JSON downloaded from Project settings > Service accounts."
}
$environmentFile = (Resolve-Path -LiteralPath $EnvironmentPath).Path
$settings = @{
    INTIVA_PLAN_PUSH_ENABLED = "true"
    FIREBASE_PROJECT_ID = $account.project_id
    FIREBASE_CREDENTIALS_BASE64 = [Convert]::ToBase64String($credentialBytes)
}
$lines = [System.Collections.Generic.List[string]]::new()
$lines.AddRange([System.IO.File]::ReadAllLines($environmentFile))
foreach ($name in $settings.Keys) {
    $lines.RemoveAll([Predicate[string]]{ param($line) $line.StartsWith("$name=") }) | Out-Null
    $lines.Add("$name=$($settings[$name])")
}
[System.IO.File]::WriteAllLines($environmentFile, $lines)
Write-Output "Firebase push configured for project $($account.project_id). Restart legacy and communications with Compose."
