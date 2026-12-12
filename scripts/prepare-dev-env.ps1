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
function Get-HostLocation {
    param([string]$RootDir)

    # 1. Optional manual override in local.properties: devspotLocation=lat,lon
    $localPropsPath = Join-Path $RootDir "local.properties"
    if (Test-Path $localPropsPath) {
        $locLine = Get-Content -Path $localPropsPath | Where-Object { $_ -match "^\s*devspotLocation\s*=" } | Select-Object -First 1
        if ($locLine) {
            $raw = ($locLine -replace "^\s*devspotLocation\s*=\s*", "").Trim()
            $parts = $raw -split ","
            if ($parts.Count -eq 2) {
                $latVal = 0.0
                $lonVal = 0.0
                $inv = [System.Globalization.CultureInfo]::InvariantCulture
                if ([double]::TryParse($parts[0].Trim(), [System.Globalization.NumberStyles]::Float, $inv, [ref]$latVal) -and
                    [double]::TryParse($parts[1].Trim(), [System.Globalization.NumberStyles]::Float, $inv, [ref]$lonVal)) {
                    return [PSCustomObject]@{ lat = $latVal; lon = $lonVal; source = "local.properties" }
                }
            }
        }
    }

    # 2. Windows Location Service (accurate Wi-Fi/GPS positioning of this PC)
    try {
        Add-Type -AssemblyName System.Device -ErrorAction Stop
        $watcher = New-Object System.Device.Location.GeoCoordinateWatcher([System.Device.Location.GeoPositionAccuracy]::High)
        $watcher.Start()
        $deadline = (Get-Date).AddSeconds(4)
        while ((Get-Date) -lt $deadline) {
            if ($watcher.Permission -eq [System.Device.Location.GeoPositionPermission]::Denied) {
                break
            }
            $coord = $watcher.Position.Location
            if ($coord -and -not $coord.IsUnknown) {
                $lat = $coord.Latitude
                $lon = $coord.Longitude
                $watcher.Stop()
                $watcher.Dispose()
                return [PSCustomObject]@{ lat = $lat; lon = $lon; source = "Windows Location" }
            }
            Start-Sleep -Milliseconds 150
        }
        $watcher.Stop()
        $watcher.Dispose()
    } catch {}

    # 3. Fallback: IP geolocation (less accurate, ISP-level)
    try {
        $ipLoc = Invoke-RestMethod -Uri "http://ip-api.com/json" -TimeoutSec 4
        if ($ipLoc -and $ipLoc.lat -and $ipLoc.lon) {
            return [PSCustomObject]@{ lat = [double]$ipLoc.lat; lon = [double]$ipLoc.lon; source = "IP ($($ipLoc.city))" }
        }
    } catch {}

    return $null
}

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
        $loc = Get-HostLocation -RootDir $ProjectRoot
        if ($loc) {
            $inv = [System.Globalization.CultureInfo]::InvariantCulture
            $latStr = ([double]$loc.lat).ToString("F6", $inv)
            $lonStr = ([double]$loc.lon).ToString("F6", $inv)
            foreach ($emu in $emulators) {
                & $adb -s $emu emu geo fix $lonStr $latStr 2>$null | Out-Null
                Write-Host "[DevSpot] Synced $emu GPS ($($loc.source)) -> ($latStr, $lonStr)"
            }
        }
    }
}

exit 0
