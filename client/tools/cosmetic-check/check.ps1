# Runs a cosmetic check script in a real client and collects its screenshots. See docs/COSMETICS.md.
# check.ps1 -Version 26.3 -Script features.txt -Bundles <folder of bundles> -Out <folder> [-Timeout seconds]
param(
    [Parameter(Mandatory)][string]$Version,
    [Parameter(Mandatory)][string]$Script,
    [Parameter(Mandatory)][string]$Bundles,
    [Parameter(Mandatory)][string]$Out,
    [int]$Timeout = 300
)
$client = (Resolve-Path "$PSScriptRoot\..\..").Path
$run = "$client\run\check\$Version"
$steps = (Resolve-Path $Script).Path.Replace('\', '/')
New-Item -ItemType Directory -Force $run, "$run\veyra-dev-bundles", $Out | Out-Null
foreach ($old in "$run\veyra-dev-bundles\*", "$run\screenshots", "$run\saves") {
    if (Test-Path $old) { Remove-Item $old -Recurse -Force -Confirm:$false }
}
Copy-Item "$Bundles\*" "$run\veyra-dev-bundles" -Recurse -Force
if (-not (Test-Path "$run\options.txt")) {
    $options = 'pauseOnLostFocus:false', 'guiScale:2', 'renderDistance:6', 'maxFps:60', 'enableVsync:false',
        'tutorialStep:none', 'onboardAccessibility:false', 'soundCategory_master:0.0', 'narrator:0'
    [IO.File]::WriteAllText("$run\options.txt", ($options -join "`n") + "`n")
}
$project = if ($Version -eq '1.8.9') { '1.8.9-ornithe' } else { "$Version-fabric" }
Add-Type 'using System; using System.Runtime.InteropServices; public class CheckWindow {
    [DllImport("user32.dll")] public static extern bool SetWindowPos(IntPtr w, IntPtr after, int x, int y, int cx, int cy, uint flags); }'
function Get-GameProcess {
    Get-CimInstance Win32_Process -Filter "name like 'java%'" |
        Where-Object { $_.CommandLine -match 'veyra\.cosmeticCheck=' -and $_.CommandLine -notmatch 'gradle-wrapper|GradleWrapperMain' }
}
$log = "$Out\$Version.log"
$gradle = Start-Process "$client\gradlew.bat" -WorkingDirectory $client -WindowStyle Hidden -PassThru `
    -RedirectStandardOutput $log -RedirectStandardError "$log.err" `
    -ArgumentList ":${project}:runClient", "-Pveyra.runDir=../../run/check/$Version", "`"-Pveyra.cosmeticCheck=$steps`"", '--console=plain'
$clock = [Diagnostics.Stopwatch]::StartNew()
$moved = @{}
while (-not $gradle.HasExited -and $clock.Elapsed.TotalSeconds -lt $Timeout) {
    Start-Sleep -Milliseconds 500
    foreach ($game in Get-GameProcess) {
        $window = (Get-Process -Id $game.ProcessId -ErrorAction SilentlyContinue).MainWindowHandle
        if ($window -and $window -ne 0 -and $moved[$game.ProcessId] -ne $window) {
            # off screen and without focus, so the check never gets in the way
            [void][CheckWindow]::SetWindowPos($window, [IntPtr]1, 6000, 100, 0, 0, 0x11)
            $moved[$game.ProcessId] = $window
        }
    }
}
if (-not $gradle.HasExited) {
    Write-Output "$Version TIMED OUT"
    Get-GameProcess | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -Confirm:$false }
    [void]$gradle.WaitForExit(20000)
}
foreach ($line in Select-String -Path $log -Pattern 'SHOT (\S+) (\S+\.png)') {
    $name, $file = $line.Matches[0].Groups[1, 2].Value
    if (Test-Path "$run\screenshots\$file") { Copy-Item "$run\screenshots\$file" "$Out\${Version}_$name.png" -Force }
}
Select-String -Path $log -Pattern 'veyra/cosmetic-check\) (LOADED|NOT LOADED|SHOT)|^BUILD' -CaseSensitive | ForEach-Object Line
