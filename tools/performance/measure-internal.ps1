# Standalone Windows diagnostic. Uses a disposable class directory, never modifies the installed files.
param(
    [Parameter(Mandatory=$true)][switch]$DemoLogin,
    [ValidateRange(1,30)][int]$Count=3
)
$ErrorActionPreference='Stop'
if (!$DemoLogin) { throw 'The login probe requires explicit demo sign-in.' }
$source=Join-Path $PWD 'src/main/java/com/movieticket'
$dir=Join-Path $PWD ('cache/phase3/probe-'+[guid]::NewGuid())
New-Item -ItemType Directory -Path $dir | Out-Null
$classpath='target/classes;target/lib/*'
if (!(Test-Path 'target/lib/HikariCP-5.1.0.jar')) { throw 'Run mvn package first.' }

# Small overlays add markers to a copy of the same source used for the build.
function Write-TimingCopy([string]$name,[hashtable]$marks) {
    $path=Join-Path $source ($name+'.java')
    $body=[IO.File]::ReadAllText($path)
    foreach ($original in $marks.Keys) {
        if (!$body.Contains($original)) { throw "Timing point missing in $name" }
        $body=$body.Replace($original,$marks[$original])
    }
    $body=$body -replace '(?m)^(package .*;)', '$1 import com.movieticket.Probe;'
    [IO.File]::WriteAllText((Join-Path $dir ([IO.Path]::GetFileName($path))),$body,[Text.UTF8Encoding]::new($false))
}

Write-TimingCopy Main @{
 'Thread.setDefaultUncaughtExceptionHandler'='Probe.mark("theme");Thread.setDefaultUncaughtExceptionHandler'
 'ThemeManager.applyGlobalTheme();'='ThemeManager.applyGlobalTheme();Probe.mark("themed");'
}
Write-TimingCopy view/LoginFrame @{
 'extends JFrame {'='extends JFrame { @Override public void paint(Graphics g){super.paint(g);Probe.painted(this,true);}'
}
Write-TimingCopy view/UserDashboardFrame @{
 'extends JFrame {'='extends JFrame { @Override public void paint(Graphics g){super.paint(g);Probe.painted(this);}'
 'JPanel sidebarPanel ='='Probe.mark("side");JPanel sidebarPanel ='
 'add(sidebarPanel, BorderLayout.WEST);'='add(sidebarPanel, BorderLayout.WEST);Probe.mark("sided");'
}
Write-TimingCopy util/DatabaseConnection @{
 'private static Connection connect() throws SQLException {'='private static Connection connect() throws SQLException { Probe.acquire();'
 'return source().getConnection();'='var borrowed=source().getConnection(); Probe.mark("connected");return borrowed;'
 'private static boolean stopped;'='private static boolean stopped; public static int physical(){return pool.getHikariPoolMXBean().getTotalConnections();}'
}
Write-TimingCopy dao/UserDAO @{
 'stmt.setQueryTimeout(4);'='Probe.mark("sql");stmt.setQueryTimeout(4);'
}
Write-TimingCopy controller/AuthenticationController @{
 'boolean passwordMatches = checkPassword(password, user.getPassword());'='Probe.mark("verify");boolean passwordMatches = checkPassword(password, user.getPassword());Probe.mark("verified");'
}
Write-TimingCopy controller/UserDashboardController @{
 'gridPanel.add(card);'='gridPanel.add(card);Probe.content();'
}
Write-TimingCopy view/components/MovieCardPanel @{
 'posterLabel.setIcon(new ImageIcon(scaled));'='posterLabel.setIcon(new ImageIcon(scaled)); Probe.mark("poster");'
}
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'Probe.java') -Destination $dir
javac -encoding UTF-8 -cp $classpath -d $dir (Get-ChildItem $dir -Filter *.java).FullName
if ($LASTEXITCODE) { throw 'Diagnostic compilation failed.' }
$env:KIE_API_KEY=''
$env:TMDB_API_KEY=''
$env:OMDB_API_KEY=''
$env:CINEBOOK_SKIP_STARTUP_SYNC='true'
for ($i=1;$i -le $Count;$i++) {
    java -cp "$dir;$classpath" com.movieticket.Probe --demo | Select-String '^METRIC|^Probe failure'
    if ($LASTEXITCODE) { throw 'Diagnostic failed.' }
}
