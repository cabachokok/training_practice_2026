param(
    [Parameter(Mandatory = $true)][string]$FfmpegArchive,
    [Parameter(Mandatory = $true)][string]$ClassesDirectory,
    [Parameter(Mandatory = $true)][string]$SqliteJar,
    [Parameter(Mandatory = $true)][string]$InputDirectory
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem

$sqlite = [System.IO.Compression.ZipFile]::OpenRead($SqliteJar)
try {
    foreach ($entry in $sqlite.Entries) {
        $name = $entry.FullName.Replace('/', '\')
        if ([string]::IsNullOrEmpty($entry.Name)) { continue }
        if ($name -ieq 'META-INF\MANIFEST.MF' -or $name -match '(?i)^META-INF\\.*\.(SF|RSA|DSA)$') { continue }
        $target = Join-Path $ClassesDirectory $name
        if (Test-Path -LiteralPath $target) { throw "SQLite JAR path collides with application file: $name" }
        $parent = Split-Path -Parent $target
        New-Item -ItemType Directory -Force -Path $parent | Out-Null
        [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $target, $false)
    }
} finally {
    $sqlite.Dispose()
}

& (Join-Path $PSScriptRoot 'prepare-ffmpeg.ps1') -Archive $FfmpegArchive -Destination $InputDirectory
Write-Output 'SQLite JDBC and verified FFmpeg files prepared for the self-contained Windows image.'
