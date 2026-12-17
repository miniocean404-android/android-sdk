param(
    [Parameter(Mandatory)]
    [ValidatePattern('^[a-z][a-z0-9]*(?:-[a-z0-9]+)*$')]
    [string[]] $Module,

    [Parameter(Mandatory)]
    [string] $Repository,

    [Parameter(Mandatory)]
    [ValidatePattern('^\d+\.\d+\.\d+(?:-[a-zA-Z0-9][a-zA-Z0-9.-]*)?$')]
    [string] $Version
)

$ErrorActionPreference = 'Stop'
if ($Version.EndsWith('-SNAPSHOT', [StringComparison]::OrdinalIgnoreCase)) {
    throw '候选包需要固定版本，请换用本轮唯一的非 SNAPSHOT 版本。'
}
if (@($Module | Sort-Object -Unique).Count -ne $Module.Count) {
    throw '请用 -Module 指定互不重复的 SDK 模块。'
}

$sdkRoot = Split-Path -Parent $PSScriptRoot
$checkoutChanges = git -C $sdkRoot status --porcelain
if ($LASTEXITCODE -ne 0 -or $checkoutChanges) {
    throw '请从要发布的干净 Git 检出运行脚本。'
}
$sourceCommit = git -C $sdkRoot rev-parse HEAD
if ($LASTEXITCODE -ne 0) {
    throw '无法读取生产提交，请检查 SDK 检出的 Git 状态。'
}

$repositoryDir = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Repository)
if ((Test-Path -LiteralPath $repositoryDir -PathType Leaf) -or
    ((Test-Path -LiteralPath $repositoryDir) -and (Get-ChildItem -LiteralPath $repositoryDir -Force | Select-Object -First 1))) {
    throw "验收仓库必须为空目录：$repositoryDir。请选择本轮专用目录。"
}

$publishingTasks = @($Module | ForEach-Object {
    $path = if ($_ -in 'components', 'datastore', 'network', 'utils') { "shared:$_" } else { $_ }
    ":{0}:publishReleasePublicationToSdkRepository" -f $path
})
& (Join-Path $sdkRoot 'gradlew.bat') -p $sdkRoot @publishingTasks "-PsdkVersion=$Version" "-PsdkRepository=$repositoryDir"
if ($LASTEXITCODE -ne 0) {
    throw "SDK 候选发布失败，请检查 Gradle 输出。模块：$($Module -join ', ')。仓库路径：$repositoryDir。"
}

$receipt = @("sourceCommit=$sourceCommit", 'group=com.miniocean404.sdk', "version=$Version")
foreach ($artifact in $Module) {
    $files = if ($artifact -eq 'network') { 'debug.aar', 'release.aar', 'pom', 'module' } else { 'aar', 'pom', 'module' }
    foreach ($extension in $files) {
        $separator = if ($extension.EndsWith('.aar')) { '-' } else { '.' }
        $relativePath = "com/miniocean404/sdk/$artifact/$Version/$artifact-$Version$separator$extension"
        $artifactPath = Join-Path $repositoryDir $relativePath
        $sha256 = (Get-FileHash -LiteralPath $artifactPath -Algorithm SHA256).Hash.ToLowerInvariant()
        $receipt += "$artifact.$extension.path=$relativePath"
        $receipt += "$artifact.$extension.sha256=$sha256"
    }
}
$receiptFile = Join-Path $repositoryDir 'sdk-publication.properties'
$receipt | Set-Content -LiteralPath $receiptFile -Encoding Ascii
Get-Content -LiteralPath $receiptFile
