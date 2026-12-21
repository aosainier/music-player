param(
    [ValidateSet('start', 'test', 'stop')]
    [string]$Action = 'start',

    [string]$NginxExe = 'nginx.exe'
)

$ErrorActionPreference = 'Stop'
$exe = (Get-Command -Name $NginxExe -CommandType Application).Source
$project = Split-Path -Parent $PSScriptRoot
$runtime = Join-Path $project 'target/nginx'
$configDirectory = Join-Path $runtime 'conf'
$logDirectory = Join-Path $runtime 'logs'
$pidFile = Join-Path $logDirectory 'nginx.pid'
$nginxPid = 0
$running = $null

if ((Test-Path -LiteralPath $pidFile) -and
    [int]::TryParse((Get-Content -LiteralPath $pidFile -Raw), [ref]$nginxPid)) {
    $running = Get-Process -Id $nginxPid -ErrorAction SilentlyContinue
    if ($running -and $running.Path -ne $exe) {
        throw "The project PID file points to a different executable: $pidFile"
    }
}

if ($Action -eq 'stop' -and !$running) {
    Write-Output 'Project Nginx is stopped.'
    return
}

if ($Action -eq 'start' -and $running) {
    Write-Output 'Project Nginx is already running at http://127.0.0.1:8081/'
    return
}

if ($Action -ne 'stop') {
    if (!(Test-Path -LiteralPath (Join-Path $project 'frontend/dist/index.html'))) {
        throw 'Build the frontend first with npm run build in frontend/.'
    }
    New-Item -ItemType Directory -Force -Path $configDirectory, $logDirectory, (Join-Path $runtime 'temp') | Out-Null
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'nginx-local.conf') -Destination (Join-Path $configDirectory 'nginx.conf')
    Copy-Item -LiteralPath (Join-Path (Split-Path -Parent $exe) 'conf/mime.types') -Destination $configDirectory
}

Push-Location -LiteralPath $runtime
try {
    if ($Action -eq 'stop') {
        & $exe -s quit
        if ($LASTEXITCODE -ne 0) { throw 'Could not stop the project Nginx.' }
        return
    }

    & $exe -t
    if ($LASTEXITCODE -ne 0) { throw 'Nginx configuration check failed.' }
    if ($Action -eq 'test') { return }

    $process = Start-Process -FilePath $exe -WorkingDirectory $runtime -WindowStyle Hidden -PassThru
    if ($process.WaitForExit(1000)) {
        throw "Nginx exited during startup. See $logDirectory/error.log."
    }
    Write-Output 'Project Nginx is listening at http://127.0.0.1:8081/'
} finally {
    Pop-Location
}
