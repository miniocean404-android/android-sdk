#Requires -Version 7.0
<#
.SYNOPSIS
检查正常或关闭压缩的 Release APK 及其 Gradle dependencies --configuration <variant>RuntimeClasspath 报告。
.EXAMPLE
./Test-DebugKitRelease.ps1 -Apk app-release.apk -RuntimeClasspath release.txt -BuildToolsDirectory C:\Android\build-tools\36.0.0 -ForbiddenLiteral staging.example.com -AllowedHostPermission android.permission.SYSTEM_ALERT_WINDOW
.DESCRIPTION
ForbiddenLiteral 接受宿主特有的测试地址、规则名、旧录制类名等。为每种正式配置单独执行。
AllowedHostPermission 仅填写宿主自身确实需要的权限。APK 字符串检查覆盖明文 UTF-8 和 UTF-16LE。
#>
param(
    [Parameter(Mandatory)][string] $Apk,
    [Parameter(Mandatory)][string] $RuntimeClasspath,
    [Parameter(Mandatory)][string] $BuildToolsDirectory,
    [ValidateNotNullOrEmpty()][string[]] $ForbiddenLiteral = @(),
    [string[]] $AllowedHostPermission = @(),
    [string[]] $DebugPermission = @('android.permission.SYSTEM_ALERT_WINDOW', 'android.permission.POST_NOTIFICATIONS')
)
$ErrorActionPreference = 'Stop'
$apkPath = (Get-Item -LiteralPath $Apk).FullName
$aaptName = if ($IsWindows) { 'aapt2.exe' } else { 'aapt2' }
$aapt = (Get-Item -LiteralPath (Join-Path $BuildToolsDirectory $aaptName)).FullName
$report = Get-Content -LiteralPath $RuntimeClasspath -Raw
$section = [regex]::Match($report, '(?im)^(?:[a-z0-9_]*Release|release)[a-z0-9_]*RuntimeClasspath[ \t]+-[^\r\n]*\r?\n(?<body>(?:(?:[|+\\ :\-]*--- |No dependencies)[^\r\n]*(?:\r?\n|$))+)')
if (!$section.Success -or $report -notmatch '(?m)^BUILD SUCCESSFUL\b' -or $report -match '\bFAILED\b') {
    throw '请提供完整、成功解析的单个 Release runtime classpath 的 Gradle dependencies 报告。'
}
$body = $section.Groups['body'].Value
if ($body -match '(?i)(?:project\s+:[\w:-]*|[:.])debug[-_]?kit(?:[:.\s-]|$)') {
    throw 'Release runtime classpath 含 DebugKit 项目或制品。'
}

$patterns = @('com[./]miniocean404[./]sdk[./]debugkit(?:[./;$]|$)', 'debugkit[_-]', '(?:^|/)debug-kit/')
$patterns += $ForbiddenLiteral | ForEach-Object { [regex]::Escape($_) }
$markers = [regex]::new(($patterns -join '|'), 'IgnoreCase,CultureInvariant')
function Assert-Clean([string] $Value, [string] $Location) {
    if ($markers.IsMatch($Value)) { throw "$Location 含调试专属标记。请核对正式变体来源。" }
}

$manifest = @(& $aapt dump xmltree --file AndroidManifest.xml $apkPath)
if ($LASTEXITCODE -ne 0 -or !($manifest -match 'E: manifest\b')) { throw 'aapt2 未能读取 APK Manifest。' }
$permissionElement = $false
foreach ($line in $manifest) {
    Assert-Clean $line 'Manifest'
    if ($line -match '^\s*E:\s+(\S+)') {
        $permissionElement = $Matches[1] -match '^uses-permission(?:-sdk-?\d+)?$'
    } elseif ($permissionElement -and $line -match ':name(?:\([^)]*\))?="([^"]+)"') {
        $name = $Matches[1]
        if ($name -cin $DebugPermission -and $name -cnotin $AllowedHostPermission) {
            throw "Manifest 含权限 $name。若该权限用于宿主正式功能，请传入 -AllowedHostPermission。"
        }
    }
}
$zip = [IO.Compression.ZipFile]::OpenRead($apkPath)
try {
    foreach ($entry in $zip.Entries) {
        $path = $entry.FullName
        Assert-Clean $path 'APK 条目名'
        if ($path -notmatch '^(?:classes\d*\.dex$|resources\.arsc$|res/|assets/)') { continue }
        $stream = $entry.Open()
        try {
            # 跨块保留足够的字符以覆盖完整标记，两种起始偏移均可出现 UTF-16LE 字符串。
            $reader = [IO.BinaryReader]::new($stream)
            $keep = 256
            foreach ($literal in $ForbiddenLiteral) { $keep = [Math]::Max($keep, 4 * $literal.Length) }
            [byte[]] $tail = @()
            while (($chunk = $reader.ReadBytes(262144)).Length) {
                [byte[]] $bytes = $tail + $chunk
                Assert-Clean ([Text.Encoding]::UTF8.GetString($bytes)) $path
                foreach ($offset in 0, 1) {
                    Assert-Clean ([Text.Encoding]::Unicode.GetString($bytes, $offset, $bytes.Length - $offset)) $path
                }
                $count = [Math]::Min($keep, $bytes.Length)
                $tail = [byte[]]::new($count)
                [Array]::Copy($bytes, $bytes.Length - $count, $tail, 0, $count)
            }
        } finally { $stream.Dispose() }
    }
} finally { $zip.Dispose() }
"PASS  APK=$apkPath SHA256=$((Get-FileHash -LiteralPath $apkPath).Hash) classpath=$RuntimeClasspath"
