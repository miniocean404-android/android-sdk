param(
    [Parameter(Mandatory)]
    [string] $Repository,

    [Parameter(Mandatory)]
    [string] $Version
)

& (Join-Path $PSScriptRoot 'Publish-SdkCandidate.ps1') -Module qrcode -Repository $Repository -Version $Version
