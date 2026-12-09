# Load optional examples into this repository's Docker Compose database.
[CmdletBinding()]
param([switch]$JobsOnly)

$ErrorActionPreference = 'Stop'
$compose = Join-Path $PSScriptRoot 'compose.yaml'
$seed = Join-Path $PSScriptRoot 'demo\bilingual.sql'
$activity = if ($JobsOnly) { 'false' } else { 'true' }

# Windows PowerShell otherwise encodes native command input as ASCII.
$OutputEncoding = [System.Text.UTF8Encoding]::new($false)
Get-Content -LiteralPath $seed -Raw -Encoding UTF8 |
    docker compose -f $compose exec -T -e PGCLIENTENCODING=UTF8 db psql -X -U kaaj -d kaaj -v "activity=$activity" -f -
if ($LASTEXITCODE -ne 0) {
    throw 'Could not load demo data. Start the Compose database and run the backend with the dev profile first.'
}
