param(
    [Parameter(Mandatory)]
    [string] $Repository,

    [Parameter(Mandatory)]
    [string] $Version
)

& (Join-Path $PSScriptRoot 'Publish-SdkCandidate.ps1') -Module qrcode,qrcode-ui,adaptive -Repository $Repository -Version $Version
