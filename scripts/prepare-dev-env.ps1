param(
    [string]$ProjectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
)

$ErrorActionPreference = "SilentlyContinue"

function Test-PortOpen {
    param([string]$HostName, [int]$Port, [int]$TimeoutMs = 300)
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $async = $client.BeginConnect($HostName, $Port, $null, $null)
        $connected = $async.AsyncWaitHandle.WaitOne($TimeoutMs, $false)
        if ($connected -and $client.Connected) {
            $client.EndConnect($async)
            $client.Close()
            return $true
        }
        $client.Close()
    } catch {}
    return $false
}

function Find-Adb {
    param([string]$RootDir)
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $candidates = @()
    $localPropsPath = Join-Path $RootDir "local.properties"
    if (Test-Path $localPropsPath) {
        $sdkLine = Get-Content -Path $localPropsPath | Where-Object { $_ -match "^\s*sdk\.dir\s*=" } | Select-Object -First 1
        if ($sdkLine) {
            $sdkDir = ($sdkLine -replace "^\s*sdk\.dir\s*=\s*", "").Trim()
            $sdkDir = $sdkDir -replace "\\:", ":" -replace "\\\\", "\"
            if ($sdkDir) {
                $candidates += (Join-Path $sdkDir "platform-tools\adb.exe")
            }
        }
    }

    if ($env:ANDROID_HOME) { $candidates += (Join-Path $env:ANDROID_HOME "platform-tools\adb.exe") }
    if ($env:ANDROID_SDK_ROOT) { $candidates += (Join-Path $env:ANDROID_SDK_ROOT "platform-tools\adb.exe") }
    if ($env:LOCALAPPDATA) { $candidates += (Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe") }

    foreach ($path in $candidates) {
        if ($path -and (Test-Path $path)) { return $path }
    }
    return $null
}

# 1. Auto-start DevSpot Backend API on port 5080 if not already running
$apiProj = Join-Path $ProjectRoot "backend\DevSpot.Api\DevSpot.Api.csproj"
if ((Test-Path $apiProj) -and -not (Test-PortOpen -HostName "127.0.0.1" -Port 5080)) {
    $dotnet = Get-Command dotnet -ErrorAction SilentlyContinue
    if ($dotnet) {
        Write-Host "[DevSpot] Starting Backend API on http://localhost:5080 ..."
        Start-Process -FilePath $dotnet.Source `
            -ArgumentList @("run", "--project", "`"$apiProj`"", "--launch-profile", "http") `
            -WorkingDirectory $ProjectRoot `
            -WindowStyle Minimized
    } else {
        Write-Host "[DevSpot][WARNING] 'dotnet' CLI not found. Install .NET 10 SDK and run: dotnet run --project backend/DevSpot.Api --launch-profile http"
    }
}

# 2. Configure adb reverse & sync emulator GPS location to host PC
$adb = Find-Adb -RootDir $ProjectRoot
if ($adb) {
    $deviceLines = & $adb devices 2>$null | Where-Object { $_ -match "\tdevice$" }
    $serials = @()
    foreach ($line in $deviceLines) {
        $serial = ($line -split "\s+")[0]
        if ($serial) { $serials += $serial }
    }

    foreach ($serial in $serials) {
        & $adb -s $serial reverse tcp:5080 tcp:5080 2>$null | Out-Null
    }

    $emulators = $serials | Where-Object { $_ -like "emulator-*" }
    if ($emulators.Count -gt 0) {
        $geoCacheFile = Join-Path $env:TEMP "devspot_host_geo.json"
        $needGeoFetch = $true
        if (Test-Path $geoCacheFile) {
            $ageMinutes = ((Get-Date) - (Get-Item $geoCacheFile).LastWriteTime).TotalMinutes
            if ($ageMinutes -lt 120) {
                $needGeoFetch = $false
            }
        }

        $loc = $null
        if ($needGeoFetch) {
            try {
                $loc = Invoke-RestMethod -Uri "http://ip-api.com/json" -TimeoutSec 4
                if ($loc -and $loc.lat -and $loc.lon) {
                    $loc | ConvertTo-Json -Compress | Set-Content -Path $geoCacheFile -Encoding UTF8
                }
            } catch {}
        } else {
            try {
                $loc = Get-Content -Path $geoCacheFile -Raw | ConvertFrom-Json
            } catch {}
        }

        if ($loc -and $loc.lat -and $loc.lon) {
            foreach ($emu in $emulators) {
                $marker = Join-Path $env:TEMP ("devspot_geo_applied_" + $emu + ".txt")
                $alreadyApplied = $false
                if (Test-Path $marker) {
                    $appliedAge = ((Get-Date) - (Get-Item $marker).LastWriteTime).TotalMinutes
                    if ($appliedAge -lt 120) { $alreadyApplied = $true }
                }
                if (-not $alreadyApplied) {
                    & $adb -s $emu emu geo fix $loc.lon $loc.lat 2>$null | Out-Null
                    "$($loc.lat),$($loc.lon)" | Set-Content -Path $marker -Encoding UTF8
                    Write-Host "[DevSpot] Synced $emu GPS -> $($loc.city) ($($loc.lat), $($loc.lon))"
                }
            }
        }
    }
}

exit 0
