param(
    [Parameter(Mandatory = $true)][string]$Archive,
    [Parameter(Mandatory = $true)][string]$Destination
)

$ErrorActionPreference = 'Stop'
$expectedHash = 'b9bbbb3acece000cbeec994f856649354e52c773807841e78908374b24d658fd'
$actualHash = (Get-FileHash -LiteralPath $Archive -Algorithm SHA256).Hash.ToLowerInvariant()
if ($actualHash -ne $expectedHash) {
    throw "FFmpeg archive checksum mismatch. Expected $expectedHash, got $actualHash"
}

New-Item -ItemType Directory -Force -Path $Destination | Out-Null
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::OpenRead($Archive)
try {
    $prefix = 'ffmpeg-9.1-essentials_build/'
    $files = @(
        @{ Entry = ($prefix + 'bin/ffprobe.exe'); Name = 'ffprobe.exe' },
        @{ Entry = ($prefix + 'LICENSE'); Name = 'FFMPEG-LICENSE.txt' },
        @{ Entry = ($prefix + 'README.txt'); Name = 'FFMPEG-BUILD-INFO.txt' }
    )
    foreach ($file in $files) {
        $entry = $zip.GetEntry($file.Entry)
        if ($null -eq $entry) { throw "Archive entry not found: $($file.Entry)" }
        $target = Join-Path $Destination $file.Name
        if (Test-Path -LiteralPath $target) { throw "Refusing to overwrite existing build input: $target" }
        [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $target, $false)
    }
} finally {
    $zip.Dispose()
}

Write-Output "FFmpeg 9.1 verified and staged: $Destination"
