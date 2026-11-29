# Build the Android APKs on Windows using Docker Desktop (nothing else to install).
#   .\build.ps1                all ABIs
#   .\build.ps1 arm64-v8a      just one (faster)
param([string]$Abis = "")
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
$deps = Get-Content deps.json -Raw | ConvertFrom-Json
$jdk = $deps.android.jdk
$clt = $deps.tools.androidCmdlineTools
docker build --platform linux/amd64 --build-arg JDK_VERSION=$jdk --build-arg CMDLINE_TOOLS=$clt -t mkxpz-android-builder tools/docker
if ($LASTEXITCODE -ne 0) { throw "docker build failed" }
docker run --rm --platform linux/amd64 `
  -v "${PWD}:/src" `
  -v mkxpz-android-sdk:/opt/android-sdk `
  -v mkxpz-gradle:/opt/gradle-home `
  mkxpz-android-builder bash /src/tools/build-android.sh $Abis
if ($LASTEXITCODE -ne 0) { throw "build failed" }
Write-Host "APKs in dist\"
