# Refresh an existing jpackage image after mvn package. Leave the launcher, icon and shortcut intact.
$ErrorActionPreference = 'Stop'
$root = Join-Path $PSScriptRoot 'dist\CineBook-App'
$exe = Join-Path $root 'CineBook-App.exe'
$app = Join-Path $root 'app'
$link = Join-Path ([Environment]::GetFolderPath('Desktop')) 'CineBook.lnk'
if (!(Test-Path -LiteralPath $link)) { throw "CineBook shortcut missing" }
$shortcut = (New-Object -ComObject WScript.Shell).CreateShortcut($link)
if ($shortcut.TargetPath -ne $exe -or !(Test-Path -LiteralPath $exe)) { throw "Unexpected CineBook shortcut target" }
if (Get-Process -Name CineBook-App -ErrorAction SilentlyContinue) { throw "Close CineBook before refreshing" }
$jar = 'MovieTicketManagementSystem-1.0-SNAPSHOT.jar'
$cfg = Join-Path $app 'CineBook-App.cfg'
$source = Join-Path $PSScriptRoot 'target'
$settings = [IO.File]::ReadAllText($cfg)
if (!$settings.Contains('app.classpath=$APPDIR\' + $jar)) { throw "Unexpected launcher configuration" }
Add-Type -AssemblyName System.IO.Compression.FileSystem
function Get-ConfigFingerprint($path) {
    $zip = [IO.Compression.ZipFile]::OpenRead($path)
    try {
        $stream = $zip.GetEntry('db.properties').Open()
        try { (Get-FileHash -InputStream $stream).Hash } finally { $stream.Dispose() }
    } finally { $zip.Dispose() }
}
if ((Get-ConfigFingerprint (Join-Path $app $jar)) -ne (Get-ConfigFingerprint (Join-Path $source $jar))) {
    throw "Desktop database configuration differs from the build. Preserving current distribution."
}
$backup = Join-Path $PSScriptRoot ('dist\backups\phase1-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $backup | Out-Null
Copy-Item -LiteralPath $app -Destination $backup -Recurse
$libs = Get-ChildItem -LiteralPath (Join-Path $source 'lib') -Filter '*.jar'
if (!($libs.Name -contains 'jackson-databind-2.19.2.jar')) { throw "Incomplete package. Run mvn package." }
foreach ($library in $libs) {
    $dest = Join-Path $app ('lib\' + $library.Name)
    Copy-Item -LiteralPath $library.FullName -Destination $dest -Force
    if ((Get-FileHash $dest).Hash -ne (Get-FileHash $library.FullName).Hash) { throw "Runtime dependency mismatch" }
    $line = 'app.classpath=$APPDIR\lib\' + $library.Name
    if (!$settings.Contains($line)) {
        $settings = $settings.Replace('[JavaOptions]', $line + [Environment]::NewLine + '[JavaOptions]')
    }
}
[IO.File]::WriteAllText($cfg, $settings, [Text.UTF8Encoding]::new($false))
Copy-Item -LiteralPath (Join-Path $source $jar) -Destination $app -Force
$hash = (Get-FileHash (Join-Path $app $jar)).Hash
if ($hash -ne (Get-FileHash (Join-Path $source $jar)).Hash) { throw "Desktop JAR mismatch" }
Write-Output "Verified $link -> $exe"
Write-Output "Verified desktop JAR and $($libs.Count) runtime dependencies. SHA256 $hash"
