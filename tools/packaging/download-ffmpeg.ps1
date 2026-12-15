param(
    [Parameter(Mandatory = $true)][string]$Url,
    [Parameter(Mandatory = $true)][string]$Archive
)

$ErrorActionPreference = 'Stop'
$expectedHash = 'b9bbbb3acece000cbeec994f856649354e52c773807841e78908374b24d658fd'
if (Test-Path -LiteralPath $Archive) {
    $cachedHash = (Get-FileHash -LiteralPath $Archive -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($cachedHash -eq $expectedHash) {
        Write-Output 'Verified FFmpeg archive cache found.'
        return
    }
    Write-Output 'Cached archive is incomplete or has a wrong checksum; downloading a fresh copy.'
}

$partial = $Archive + '.part'
Invoke-WebRequest -Uri $Url -OutFile $partial
$actualHash = (Get-FileHash -LiteralPath $partial -Algorithm SHA256).Hash.ToLowerInvariant()
if ($actualHash -ne $expectedHash) {
    throw "FFmpeg archive checksum mismatch. Expected $expectedHash, got $actualHash"
}
Move-Item -LiteralPath $partial -Destination $Archive -Force
Write-Output 'FFmpeg download verified and cached.'
