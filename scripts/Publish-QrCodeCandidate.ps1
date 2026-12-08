param(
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

& (Join-Path $sdkRoot 'gradlew.bat') -p $sdkRoot :qrcode:publishReleasePublicationToSdkRepository "-PsdkVersion=$Version" "-PsdkRepository=$repositoryDir"
if ($LASTEXITCODE -ne 0) {
    throw "二维码候选发布失败，请检查 Gradle 输出。仓库路径：$repositoryDir。"
}

$receipt = @("sourceCommit=$sourceCommit", 'group=com.miniocean404.sdk', "version=$Version")
foreach ($extension in @('aar', 'pom', 'module')) {
    $relativePath = "com/miniocean404/sdk/qrcode/$Version/qrcode-$Version.$extension"
    $artifactPath = Join-Path $repositoryDir $relativePath
    $sha256 = (Get-FileHash -LiteralPath $artifactPath -Algorithm SHA256).Hash.ToLowerInvariant()
    $receipt += "qrcode.$extension.path=$relativePath"
    $receipt += "qrcode.$extension.sha256=$sha256"
}
$receiptFile = Join-Path $repositoryDir 'sdk-publication.properties'
$receipt | Set-Content -LiteralPath $receiptFile -Encoding Ascii
Get-Content -LiteralPath $receiptFile
