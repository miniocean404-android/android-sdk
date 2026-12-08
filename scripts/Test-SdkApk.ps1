#Requires -Version 7.0
<#
.SYNOPSIS
    核对独立宿主 APK 的播放器 Manifest 边界、Cling 元数据排除和原生库。
.DESCRIPTION
    传入实际 Release APK、Android SDK Build Tools 35.0.0 或更高版本目录，以及 NDK 中
    包含 llvm-readelf 的目录。标准输出可与同轮发布清单一起保存。失败时返回非零退出码。
    64 位原生库须由 zipalign 核对 APK 内的偏移，并检查各 ELF LOAD 段。
    实机报告补录 adb shell getconf PAGE_SIZE、关闭 16 KB 兼容模式后的结果、实际 FFmpeg 解码器和 APK 的 SHA-256。
.PARAMETER ExpectedShareAuthority
    player-ui 模式必填。传入打包后完整的分享 authority，包含构建变体附加的 applicationIdSuffix。
.PARAMETER ExpectedAbis
    传入本轮 APK 承诺支持的完整 ABI 集合，例如 arm64-v8a,x86_64。
.EXAMPLE
    .\Test-SdkApk.ps1 -Apk .\player-demo-release.apk -BuildToolsDirectory C:\Android\build-tools\37.0.0 -ReadElfDirectory C:\Android\ndk\27.1.12297006\toolchains\llvm\prebuilt\windows-x86_64\bin -Mode player -ExpectedAbis armeabi-v7a,arm64-v8a,x86,x86_64
.EXAMPLE
    .\Test-SdkApk.ps1 -Apk .\player-ui-demo-release.apk -BuildToolsDirectory C:\Android\build-tools\37.0.0 -ReadElfDirectory C:\Android\ndk\27.1.12297006\toolchains\llvm\prebuilt\windows-x86_64\bin -Mode player-ui -ExpectedAbis armeabi-v7a,arm64-v8a,x86,x86_64 -ExpectedShareAuthority com.miniocean404.sdkdemo.playerui.sharecheck.demo.exports
#>
param(
    [Parameter(Mandatory)]
    [string] $Apk,
    [Parameter(Mandatory)]
    [string] $BuildToolsDirectory,
    [Parameter(Mandatory)]
    [string] $ReadElfDirectory,
    [Parameter(Mandatory)]
    [ValidateSet('player', 'player-ui')]
    [string] $Mode,
    [Parameter(Mandatory)]
    [ValidateSet('armeabi-v7a', 'arm64-v8a', 'x86', 'x86_64', 'riscv64', IgnoreCase = $false)]
    [string[]] $ExpectedAbis,
    [ValidatePattern('^[a-zA-Z0-9_]+(?:[.-][a-zA-Z0-9_]+)*$')]
    [string] $ExpectedShareAuthority
)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
$androidNamespace = 'http://schemas.android.com/apk/res/android'

function Invoke-ApkTool([string] $Tool, [string[]] $Arguments) {
    $output = @(& $Tool @Arguments 2>&1)
    if ($LASTEXITCODE -ne 0) {
        $diagnostics = @($output | Where-Object { $_ -match '\bBAD\b' } | Select-Object -First 10)
        $diagnostics += $output | Select-Object -Last 5
        throw "$(Split-Path -Leaf $Tool) $($Arguments -join ' ') 退出码 $LASTEXITCODE。$($diagnostics -join [Environment]::NewLine)"
    }
    $output | ForEach-Object { [string] $_ }
}

function ConvertFrom-AaptManifestTree([string[]] $Lines) {
    $document = [System.Xml.XmlDocument]::new()
    $elements = [System.Collections.Generic.Stack[System.Tuple[int, System.Xml.XmlElement]]]::new()
    foreach ($line in $Lines) {
        if ($line -match '^(?<indent>\s*)E:\s+(?<tag>[\w.-]+)\s') {
            $indent = $Matches.indent.Length
            $element = $document.CreateElement($Matches.tag)
            while ($elements.Count -gt 0 -and $elements.Peek().Item1 -ge $indent) {
                [void] $elements.Pop()
            }
            if ($elements.Count -eq 0) {
                [void] $document.AppendChild($element)
            } else {
                [void] $elements.Peek().Item2.AppendChild($element)
            }
            $elements.Push([System.Tuple[int, System.Xml.XmlElement]]::new($indent, $element))
        } elseif ($line -match '^\s*A:\s+(?<name>[^\s(=]+)(?:\([^)]*\))?=(?<value>.*)$') {
            $name = $Matches.name
            $value = $Matches.value
            if ($value -match '^"(?<text>[^"]*)"(?:\s+\(Raw:.*\))?$') {
                $value = $Matches.text
            } else {
                $value = $value -replace '\s+\(Raw:.*\)$', ''
            }
            $element = $elements.Peek().Item2
            if ($name -match '^(?:android|http://schemas\.android\.com/apk/res/android):(?<local>[\w.-]+)$') {
                [void] $element.SetAttribute($Matches.local, $androidNamespace, $value)
            } elseif ($name -match '^[\w.-]+$') {
                $element.SetAttribute($name, $value)
            }
        }
    }
    return ,$document
}

if (($Mode -eq 'player-ui') -ne [bool] $ExpectedShareAuthority) {
    throw '请仅在 -Mode player-ui 时传入 -ExpectedShareAuthority，并使用 APK 中完整的分享 authority。'
}

$executableSuffix = if ($IsWindows) { '.exe' } else { '' }
$apkPath = (Get-Item -LiteralPath $Apk).FullName
$aapt2 = (Get-Item -LiteralPath (Join-Path $BuildToolsDirectory "aapt2$executableSuffix")).FullName
$zipalign = (Get-Item -LiteralPath (Join-Path $BuildToolsDirectory "zipalign$executableSuffix")).FullName
$readElf = (Get-Item -LiteralPath (Join-Path $ReadElfDirectory "llvm-readelf$executableSuffix")).FullName

"apk.path=$apkPath"
"apk.sha256=$((Get-FileHash -LiteralPath $apkPath -Algorithm SHA256).Hash.ToLowerInvariant())"
"mode=$Mode"
"buildTools.directory=$(Split-Path -Parent $aapt2)"
"aapt2.version=$(Invoke-ApkTool $aapt2 @('version'))"
"readElf.path=$readElf"
"readElf.version=$((Invoke-ApkTool $readElf @('--version')) -join ' ')"

$manifestTree = Invoke-ApkTool $aapt2 @('dump', 'xmltree', '--file', 'AndroidManifest.xml', $apkPath)
$manifest = ConvertFrom-AaptManifestTree $manifestTree
if ($null -eq $manifest.DocumentElement) {
    throw '未从 aapt2 输出读取到 AndroidManifest.xml。请核对 APK 和 Build Tools 版本。'
}
$package = $manifest.DocumentElement.GetAttribute('package')
if (!$package -or $manifest.SelectNodes('/manifest/application').Count -ne 1) {
    throw '无法识别打包后的 AndroidManifest.xml。请核对 APK 和 Build Tools 版本。'
}
Invoke-ApkTool $aapt2 @('dump', 'badging', $apkPath) |
    Where-Object { $_ -cmatch '^(package|sdkVersion|targetSdkVersion):' }

$permissions = @($manifest.SelectNodes('/manifest/*[starts-with(local-name(), "uses-permission")]') |
    ForEach-Object { $_.GetAttribute('name', $androidNamespace) })
if ($permissions -ccontains '') {
    throw '无法从 aapt2 输出读取 AndroidManifest.xml 中的权限名。'
}
"manifest.permissions=$($permissions -join ', ')"

$serviceName = 'com.miniocean404.sdk.player.PlaybackService'
$services = @($manifest.SelectNodes('/manifest/application/service') | Where-Object {
    $_.GetAttribute('name', $androidNamespace) -ceq $serviceName
})
if ($services.Count -ne 1) {
    throw "APK 须有一个 $serviceName，找到 $($services.Count) 个。"
}
$serviceType = $services[0].GetAttribute('foregroundServiceType', $androidNamespace)
$exported = $services[0].GetAttribute('exported', $androidNamespace)
if ($serviceType -cnotmatch '^(?:mediaPlayback|(?:\(type 0x11\)\s*)?0x0*2)$' -or
    $exported -cnotmatch '^(?:false|(?:\(type 0x12\)\s*)?0x0+)$') {
    throw "播放服务属性不符。foregroundServiceType=$serviceType（期望 mediaPlayback），exported=$exported（期望 false）。"
}
foreach ($permission in @('android.permission.FOREGROUND_SERVICE', 'android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK')) {
    if ($permissions -cnotcontains $permission) {
        throw "APK 缺少播放前台服务权限 $permission。"
    }
}
"manifest.playbackService=$serviceName foregroundServiceType=mediaPlayback exported=false"

$sharePathName = '(?:[\w.]+:)?xml/(?:player_video_paths|player_demo_export_paths)'
$sharePathsIds = @(Invoke-ApkTool $aapt2 @('dump', 'resources', '--no-values', $apkPath) | ForEach-Object {
    if ($_ -match "^\s*resource\s+(?<resource>0x[0-9a-f]+)\s+$sharePathName(?:\s|$)") {
        $Matches.resource
    }
})
$shareProviders = @($manifest.SelectNodes('/manifest/application/provider') | Where-Object {
    $provider = $_
    $authority = $provider.GetAttribute('authorities', $androidNamespace)
    $paths = @($provider.SelectNodes('./meta-data') | Where-Object {
        $_.GetAttribute('name', $androidNamespace) -ceq 'android.support.FILE_PROVIDER_PATHS'
    } | ForEach-Object {
        $_.GetAttribute('resource', $androidNamespace) -replace '^@', ''
    })
    ($ExpectedShareAuthority -and ($authority -csplit ';') -ccontains $ExpectedShareAuthority) -or
        $authority -cmatch '\.player\.video(?:;|$)' -or
        $provider.GetAttribute('name', $androidNamespace) -cmatch '\.(?:PlayerVideoFileProvider|PlayerDemoFileProvider)$' -or
        @($paths | Where-Object { $sharePathsIds -contains $_ -or $_ -cmatch "^$sharePathName$" }).Count -gt 0
})

if ($Mode -eq 'player') {
    $uiPermissions = @('ACCESS_WIFI_STATE', 'CHANGE_WIFI_MULTICAST_STATE', 'ACCESS_LOCAL_NETWORK',
        'NEARBY_WIFI_DEVICES', 'RECORD_AUDIO', 'FOREGROUND_SERVICE_MICROPHONE', 'FOREGROUND_SERVICE_MEDIA_PROJECTION') |
        ForEach-Object { "android.permission.$_" }
    $unexpectedPermissions = @($permissions | Where-Object { $_ -cin $uiPermissions })
    $components = $manifest.SelectNodes('/manifest/application/*[self::activity or self::activity-alias or self::service or self::receiver or self::provider]')
    $unexpectedComponents = @($components | ForEach-Object { $_.GetAttribute('name', $androidNamespace) } |
        Where-Object { $_ -cmatch '^(?:com\.miniocean404\.(?:sdk\.)?player\.ui\.|org\.fourthline\.cling\.|com\.google\.android\.gms\.cast\.)|\.(?:CastPageActivity|DLNACastService)$' })
    $unexpectedQueries = @($manifest.SelectNodes('/manifest/queries/intent/action') |
        ForEach-Object { $_.GetAttribute('name', $androidNamespace) } |
        Where-Object { $_ -cmatch '^(?:android\.speech\.|android\.intent\.action\.SEND(?:_MULTIPLE)?$)' })
    if ($unexpectedPermissions.Count -or $unexpectedComponents.Count -or $unexpectedQueries.Count -or $shareProviders.Count) {
        $authorities = $shareProviders | ForEach-Object { $_.GetAttribute('authorities', $androidNamespace) }
        throw "player APK 混入播放器界面声明。权限 [$($unexpectedPermissions -join ', ')] 组件 [$($unexpectedComponents -join ', ')] 查询 [$($unexpectedQueries -join ', ')] 分享 authority [$($authorities -join ', ')]。"
    }
    'manifest.playerBoundary=passed'
} else {
    if ($shareProviders.Count -ne 1) {
        $authorities = $shareProviders | ForEach-Object { $_.GetAttribute('authorities', $androidNamespace) }
        throw "APK 须有一个播放器分享 Provider，找到 $($shareProviders.Count) 个 [$($authorities -join ', ')]。期望 $ExpectedShareAuthority。"
    }
    $provider = $shareProviders[0]
    $authority = $provider.GetAttribute('authorities', $androidNamespace)
    $exported = $provider.GetAttribute('exported', $androidNamespace)
    $grants = $provider.GetAttribute('grantUriPermissions', $androidNamespace)
    if ($authority -cne $ExpectedShareAuthority -or
        $exported -notmatch '^(?:false|(?:\(type 0x12\)\s*)?0x0+)$' -or
        $grants -notmatch '^(?:true|(?:\(type 0x12\)\s*)?0xffffffff)$') {
        throw "分享 Provider 属性不符。authority=$authority（期望 $ExpectedShareAuthority），exported=$exported（期望 false），grantUriPermissions=$grants（期望 true）。"
    }
    "manifest.shareProvider=$($provider.GetAttribute('name', $androidNamespace)) authority=$authority exported=false grantUriPermissions=true"
}

$archive = [System.IO.Compression.ZipFile]::OpenRead($apkPath)
try {
    if ($null -ne $archive.GetEntry('META-INF/beans.xml')) {
        throw 'APK 仍包含 META-INF/beans.xml。请在宿主的 Release 打包配置中精确排除此路径。'
    }
    'apk.META-INF/beans.xml=absent'

    $libraries = @($archive.Entries | Where-Object { $_.FullName -cmatch '^lib/[^/]+/[^/]+\.so$' } |
        Sort-Object -Property FullName)
    $abis = @($libraries | ForEach-Object { $_.FullName.Split('/')[1] } | Sort-Object -Unique)
    $expected = @($ExpectedAbis | Sort-Object -Unique)
    if (($abis -join ',') -cne ($expected -join ',')) {
        throw "APK ABI 集合不符。预期 [$($expected -join ', ')]，实际 [$($abis -join ', ')]。"
    }
    "apk.abis=$($abis -join ', ') expected=$($expected -join ', ')"
    foreach ($abi in $abis) {
        $jniPath = "lib/$abi/libffmpegJNI.so"
        $jni = $archive.GetEntry($jniPath)
        if ($null -eq $jni -or $jni.Length -eq 0) {
            throw "APK 缺少有效的 $jniPath。请检查 Jellyfin Media3 FFmpeg 解码器的 Release 打包结果。"
        }
        "apk.ffmpegJni=$jniPath bytes=$($jni.Length)"
    }

    $libraries64 = @($libraries | Where-Object { $_.FullName -cmatch '^lib/(?:arm64-v8a|x86_64|riscv64)/' })
    if ($libraries64.Count -eq 0) {
        'apk.16KiB=not-applicable (no 64-bit ABI)'
    } else {
        $zipEntries = [System.Collections.Generic.Dictionary[string, string]]::new([StringComparer]::Ordinal)
        $zipOutput = Invoke-ApkTool $zipalign @('-c', '-P', '16', '-v', '4', $apkPath)
        foreach ($line in $zipOutput) {
            if ($line -cmatch '^\s*\d+\s+(?<entry>lib/(?:arm64-v8a|x86_64|riscv64)/[^/]+\.so)\s+\([^)]+\)\s*$') {
                $zipEntries[$Matches.entry] = $line.Trim()
            }
        }
        $tempLibrary = [System.IO.Path]::GetTempFileName()
        try {
            foreach ($entry in $libraries64) {
                $zipLine = $zipEntries[$entry.FullName]
                if ($zipLine -notmatch '\(OK\)$') {
                    throw "无法用 zipalign 证明 $($entry.FullName) 的 16 KiB ZIP 偏移。请核对 Release 以未压缩方式打包该库。读数 [$zipLine]。"
                }
                "zipalign.16KiB=$zipLine"
                [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $tempLibrary, $true)
                $headers = Invoke-ApkTool $readElf @('-Wl', $tempLibrary)
                $loadSegments = @($headers | Where-Object { $_ -cmatch '^\s*LOAD\s' })
                if ($loadSegments.Count -eq 0) {
                    throw "$($entry.FullName) 没有可核对的 ELF LOAD 段。"
                }
                foreach ($segment in $loadSegments) {
                    if ($segment -notmatch '^\s*LOAD\s+0x(?<offset>[0-9a-f]+)\s+0x(?<address>[0-9a-f]+)\s+.*\s0x(?<align>[0-9a-f]+)\s*$') {
                        throw "无法读取 $($entry.FullName) 的 ELF LOAD 段。读数 [$segment]。"
                    }
                    $offset = [Convert]::ToUInt64($Matches.offset, 16)
                    $address = [Convert]::ToUInt64($Matches.address, 16)
                    $align = [Convert]::ToUInt64($Matches.align, 16)
                    if ($align -lt 16384 -or ($align -band ($align - 1)) -ne 0 -or ($offset % $align) -ne ($address % $align)) {
                        throw "$($entry.FullName) 的 ELF LOAD 段未满足 16 KiB 对齐。读数 [$segment]。"
                    }
                    "elf.load=$($entry.FullName) $($segment.Trim())"
                }
            }
        } finally {
            [System.IO.File]::Delete($tempLibrary)
        }
    }
} finally {
    $archive.Dispose()
}

"apk.result=passed ($package)"
'device.pending=adb shell getconf PAGE_SIZE; 16 KiB compatibility mode disabled; selected FFmpeg decoder per ABI'
