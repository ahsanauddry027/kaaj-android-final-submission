# Run from PowerShell to install the local Windows x64 speech recognizer for Kaaj.
$ErrorActionPreference = 'Stop'
$destination = Join-Path $PSScriptRoot 'data\voice-tools'
$null = New-Item -ItemType Directory -Force -Path $destination
function Get-VerifiedFile($url, $file, $hash) {
    if ((Test-Path -LiteralPath $file) -and (Get-FileHash -LiteralPath $file).Hash -eq $hash) { return }
    $partial = "$file.$([guid]::NewGuid()).part"
    try {
        curl.exe --fail --location --silent --show-error --retry 2 --output $partial $url
        if ($LASTEXITCODE -ne 0 -or (Get-FileHash -LiteralPath $partial).Hash -ne $hash) {
            throw "Download or checksum failed for $url"
        }
        Move-Item -LiteralPath $partial -Destination $file -Force
    } finally {
        if (Test-Path -LiteralPath $partial) { Remove-Item -LiteralPath $partial }
    }
}
$archive = Join-Path $destination 'whisper-bin-x64.zip'
Get-VerifiedFile 'https://github.com/ggml-org/whisper.cpp/releases/download/v1.9.2/whisper-bin-x64.zip' $archive '49dcc16de826f20bd53d44f947a1ae49dfa81f86cad67a64d80820cb192d674a'
Expand-Archive -LiteralPath $archive -DestinationPath $destination -Force
Get-VerifiedFile 'https://huggingface.co/ggerganov/whisper.cpp/resolve/5359861c739e955e79d9a303bcbc70fb988958b1/ggml-small-q5_1.bin?download=true' (Join-Path $destination 'ggml-small-q5_1.bin') 'ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb'
Get-VerifiedFile 'https://huggingface.co/SayedShaun/bengali-whisper-medium-ggml/resolve/06e5be79bab49db9ebeff3ce8e8fb9d31fd9f800/ggml-model-q4_0.bin?download=true' (Join-Path $destination 'bengali-medium-q4_0.bin') '6ccc65d58a7915f8d9a6d3d45ec2d6d10c784bd2c7b40a5a6b053712040b51d1'
Write-Output 'Local voice transcription is ready.'
