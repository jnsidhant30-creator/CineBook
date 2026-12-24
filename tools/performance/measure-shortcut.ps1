# Run from the repository root in a dedicated PowerShell process.
# Times the jpackage child window. Only the CineBook login started by this loop may be closed.
param([ValidateRange(1,30)][int]$count=3,[switch]$leaveOpen)
$ErrorActionPreference='Stop'
$env:CINEBOOK_SKIP_STARTUP_SYNC='true'
$link=Join-Path ([Environment]::GetFolderPath('Desktop')) 'CineBook.lnk'
$exe=Join-Path $PWD 'dist\CineBook-App\CineBook-App.exe'
if ((New-Object -ComObject WScript.Shell).CreateShortcut($link).TargetPath -ne $exe) {throw 'Mismatch'}
function Close-CineLogin($p) {
 $p.Refresh()
 if($p.Path -ne $exe -or $p.MainWindowTitle -ne 'CineBook - Cinematic Login'){throw 'Unexpected window'}
 if(!$p.CloseMainWindow() -or !$p.WaitForExit(15000)){throw 'Not closed'}
}
if (Get-Process CineBook-App -ErrorAction SilentlyContinue) { throw 'Close CineBook before benchmarking.' }
Start-Sleep -Milliseconds 500
for($i=1;$i -le $count;$i++){
 $start=Get-Date
 $sw=[Diagnostics.Stopwatch]::StartNew()
 Start-Process -FilePath $link
 do {
  Start-Sleep -Milliseconds 20
  $p=[Diagnostics.Process]::GetProcessesByName('CineBook-App') | Where-Object {$_.StartTime -ge $start -and $_.MainWindowTitle -eq 'CineBook - Cinematic Login' -and $_.Path -eq $exe} | Select-Object -First 1
 } while(!$p -and $sw.ElapsedMilliseconds -lt 60000)
 if (!$p){throw 'No login'}
 $window=$sw.ElapsedMilliseconds
 $responsive=$p.Responding
 $ready=$sw.ElapsedMilliseconds
 "trial=$i processMs=$([int]($p.StartTime-$start).TotalMilliseconds) visibleMs=$window respondsMs=$ready responsive=$responsive"
 Start-Sleep -Milliseconds 1800
 if($i -lt $count -or !$leaveOpen){Close-CineLogin $p; Start-Sleep -Milliseconds 500}
}
