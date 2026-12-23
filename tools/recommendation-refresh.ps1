param(
    [ValidateSet('itemcf','semantic','all')]
    [string]$Mode = 'itemcf',
    [string]$Python = 'python',
    [string]$Metadata,
    [ValidateRange(0, 10080)]
    [int]$IntervalMinutes = 0
)

$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$pythonExe = (Get-Command -Name $Python -CommandType Application).Source
$metadataPath = if ($Metadata) { (Resolve-Path -LiteralPath $Metadata).Path }
if ($Metadata -and $Mode -eq 'itemcf') {
    throw 'Metadata applies to semantic recommendations.'
}

$pipelines = if ($Mode -eq 'all') { @('itemcf','semantic') } else { @($Mode) }
Push-Location -LiteralPath $project
try {
    do {
        foreach ($pipeline in $pipelines) {
            $arguments = @('-m','recommendation.build_index',$pipeline)
            if ($pipeline -eq 'semantic' -and $metadataPath) {
                $arguments += @('--metadata',$metadataPath)
            }
            & $pythonExe @arguments
            if ($LASTEXITCODE -ne 0) {
                if ($IntervalMinutes -eq 0) {
                    throw "Recommendation job '$pipeline' exited with code $LASTEXITCODE."
                }
                Write-Warning "Recommendation job '$pipeline' exited with code $LASTEXITCODE. Retrying at the next interval."
            }
        }
        if ($IntervalMinutes -gt 0) {
            Start-Sleep -Seconds ($IntervalMinutes * 60)
        }
    } while ($IntervalMinutes -gt 0)
} finally {
    Pop-Location
}
