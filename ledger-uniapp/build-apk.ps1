#Requires -Version 5.1
<#
.SYNOPSIS
    家庭账本（family-ledger / ledger-uniapp）本地离线打包 Android APK。

.DESCRIPTION
    读取 HBuilderX「发行 → 原生 App-本地打包 → 生成本地打包 App 资源」生成的
    unpackage\resources\__UNI__xxxxxxxx 目录，将其导入 DCloud 官方 Android 离线 SDK
    中的 HBuilder-Integrate-AS 工程，再调用 Gradle 打出 debug 或 release APK。

    这是本项目自己的正常离线打包流程，不是反编译或重签别人的包。

    官方文档：
      离线 SDK 下载：https://nativesupport.dcloud.net.cn/AppDocs/download/android.html
      导入资源：    https://nativesupport.dcloud.net.cn/AppDocs/importfeproject/android
      环境与配置：  https://nativesupport.dcloud.net.cn/AppDocs/usesdk/android
      申请 AppKey： https://dev.dcloud.net.cn/

.PARAMETER Check
    只检查环境与配置，不执行构建。

.PARAMETER BuildType
    debug（默认，使用 Android 调试证书）或 release（必须提供签名证书）。

.PARAMETER SdkRoot
    DCloud Android 离线 SDK 解压根目录。也可用环境变量 DCLOUD_SDK。
    默认：本仓库上一级的 android-sdk，即 D:\me\family-ledger\android-sdk

.PARAMETER ResourceDir
    本地打包资源目录（应包含 www\manifest.json）。默认自动读取 manifest 的 appid。

.PARAMETER AndroidSdk
    Android SDK 路径。默认依次尝试 ANDROID_HOME / ANDROID_SDK_ROOT / %LOCALAPPDATA%\Android\Sdk。

.PARAMETER PackageName
    可选。写入 applicationId（包名）。不填则保留离线 SDK 工程里的原值。
    修改包名后必须重新申请并配置对应的离线打包 AppKey。

.PARAMETER AppKey
    可选。DCloud 离线打包 AppKey（也可放在 keystore.properties 的 appKey= 或环境变量 DCLOUD_APPKEY）。
    3.1.10 起离线打包需要在开发者中心申请。

.PARAMETER Keystore, KeystorePassword, KeyAlias, KeyPassword
    release 签名证书。更推荐写入 keystore.properties（不要提交到 Git）。

.PARAMETER PropertiesFile
    属性文件路径，默认：脚本同目录 keystore.properties。

.PARAMETER OutputDir
    APK 复制目标。默认：ledger-uniapp\unpackage\release\apk

.PARAMETER Install
    构建成功后用 adb install -r 装到已连接的设备。

.EXAMPLE
    # 先检查环境（未下载离线 SDK 时会提示放置位置）
    .\build-apk.ps1 -Check

    # 打 debug 包（需已解压离线 SDK）
    .\build-apk.ps1

    # 打 release 包（需 keystore.properties）
    .\build-apk.ps1 -BuildType release

    # 指定离线 SDK 路径
    .\build-apk.ps1 -SdkRoot "D:\sdk\Android-SDK@5.34"
#>
[CmdletBinding()]
param(
    [switch]$Check,
    [ValidateSet('debug', 'release')]
    [string]$BuildType = 'debug',
    [string]$SdkRoot,
    [string]$ResourceDir,
    [string]$AndroidSdk,
    [string]$PackageName,
    [string]$AppKey,
    [string]$Keystore,
    [string]$KeystorePassword,
    [string]$KeyAlias,
    [string]$KeyPassword,
    [string]$PropertiesFile,
    [string]$OutputDir,
    [switch]$Install,
    [Alias('h')]
    [switch]$Help
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
try { chcp 65001 | Out-Null } catch { }

function Write-Info([string]$Message) { Write-Host "[INFO] $Message" -ForegroundColor Cyan }
function Write-Warn2([string]$Message) { Write-Host "[WARN] $Message" -ForegroundColor Yellow }
function Write-Err2([string]$Message) { Write-Host "[ERROR] $Message" -ForegroundColor Red }
function Fail([string]$Message) { Write-Err2 $Message; exit 1 }

if ($Help) {
    Get-Help $MyInvocation.MyCommand.Path -Detailed
    exit 0
}

# ---------------------------------------------------------------------------
# 路径
# ---------------------------------------------------------------------------
$UniAppRoot = $PSScriptRoot
$RepoRoot = Split-Path -Parent $UniAppRoot
$DefaultSdkRoot = Join-Path $RepoRoot 'android-sdk'
$ProjectManifest = Join-Path $UniAppRoot 'manifest.json'
$DefaultOutputDir = Join-Path $UniAppRoot 'unpackage\release\apk'
$DefaultProperties = Join-Path $UniAppRoot 'keystore.properties'

if (-not $SdkRoot) { $SdkRoot = if ($env:DCLOUD_SDK) { $env:DCLOUD_SDK } else { $DefaultSdkRoot } }
if (-not $PropertiesFile) { $PropertiesFile = $DefaultProperties }
if (-not $OutputDir) { $OutputDir = $DefaultOutputDir }
if (-not $AppKey -and $env:DCLOUD_APPKEY) { $AppKey = $env:DCLOUD_APPKEY }

# 从 keystore.properties 补充参数（命令行优先）
$Props = @{}
if (Test-Path -LiteralPath $PropertiesFile) {
    Get-Content -LiteralPath $PropertiesFile -Encoding UTF8 | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith('#') -and $line -match '^(.*?)=(.*)$') {
            $Props[$matches[1].Trim()] = $matches[2].Trim()
        }
    }
    if (-not $Keystore -and $Props['storeFile']) { $Keystore = $Props['storeFile'] }
    if (-not $KeystorePassword -and $Props['storePassword']) { $KeystorePassword = $Props['storePassword'] }
    if (-not $KeyAlias -and $Props['keyAlias']) { $KeyAlias = $Props['keyAlias'] }
    if (-not $KeyPassword -and $Props['keyPassword']) { $KeyPassword = $Props['keyPassword'] }
    if (-not $PackageName -and $Props['applicationId']) { $PackageName = $Props['applicationId'] }
    if (-not $PackageName -and $Props['packageName']) { $PackageName = $Props['packageName'] }
    if (-not $AppKey -and $Props['appKey']) { $AppKey = $Props['appKey'] }
}

function Resolve-ExistingPath([string]$Path) {
    if (-not $Path) { return $null }
    try { return (Resolve-Path -LiteralPath $Path).Path } catch { return $Path }
}

# ---------------------------------------------------------------------------
# 读取 manifest（优先资源包里的 www\manifest.json）
# ---------------------------------------------------------------------------
function Get-JsonObject([string]$Path) {
    $raw = Get-Content -LiteralPath $Path -Raw -Encoding UTF8
    return $raw | ConvertFrom-Json
}

function Read-AppMeta {
    param([string]$ResDir, [string]$FallbackManifest)

    $wwwManifest = $null
    if ($ResDir) {
        $cand = Join-Path $ResDir 'www\manifest.json'
        if (Test-Path -LiteralPath $cand) { $wwwManifest = $cand }
        elseif ((Split-Path $ResDir -Leaf) -eq 'www' -and (Test-Path (Join-Path $ResDir 'manifest.json'))) {
            $wwwManifest = Join-Path $ResDir 'manifest.json'
        }
    }
    if ($wwwManifest) {
        $m = Get-JsonObject $wwwManifest
        return [pscustomobject]@{
            AppId       = [string]$m.id
            AppName     = [string]$m.name
            VersionName = [string]$m.version.name
            VersionCode = [string]$m.version.code
            Manifest    = $wwwManifest
        }
    }
    if (-not (Test-Path -LiteralPath $FallbackManifest)) {
        Fail "找不到 manifest.json：$FallbackManifest"
    }
    $p = Get-JsonObject $FallbackManifest
    return [pscustomobject]@{
        AppId       = [string]$p.appid
        AppName     = [string]$p.name
        VersionName = [string]$p.versionName
        VersionCode = [string]$p.versionCode
        Manifest    = $FallbackManifest
    }
}

# 自动定位资源目录
if (-not $ResourceDir) {
    $projMeta = $null
    if (Test-Path -LiteralPath $ProjectManifest) { $projMeta = Get-JsonObject $ProjectManifest }
    $resRoot = Join-Path $UniAppRoot 'unpackage\resources'
    if ($projMeta -and $projMeta.appid) {
        $guess = Join-Path $resRoot $projMeta.appid
        if (Test-Path -LiteralPath $guess) { $ResourceDir = $guess }
    }
    if (-not $ResourceDir -and (Test-Path -LiteralPath $resRoot)) {
        $unis = @(Get-ChildItem -LiteralPath $resRoot -Directory | Where-Object { $_.Name -like '__UNI__*' })
        if ($unis.Count -eq 1) { $ResourceDir = $unis[0].FullName }
        elseif ($unis.Count -gt 1) {
            Fail "unpackage\resources 下有多个资源目录，请用 -ResourceDir 指定：`n  $($unis.FullName -join "`n  ")"
        }
    }
}

# 若用户传了 ...\www，提到上一级
if ($ResourceDir -and (Split-Path -Leaf $ResourceDir) -eq 'www') {
    $ResourceDir = Split-Path -Parent $ResourceDir
}

$Meta = Read-AppMeta -ResDir $ResourceDir -FallbackManifest $ProjectManifest
if (-not $Meta.AppId) { Fail "manifest 中没有 appid / id" }
if (-not $ResourceDir) {
    $ResourceDir = Join-Path $UniAppRoot ("unpackage\resources\" + $Meta.AppId)
}

Write-Host "============================================================" -ForegroundColor Green
Write-Host " 家庭账本 uni-app 本地离线打包 APK" -ForegroundColor Green
Write-Host "============================================================" -ForegroundColor Green
Write-Info "应用名     : $($Meta.AppName)"
Write-Info "AppID      : $($Meta.AppId)"
Write-Info "版本       : $($Meta.VersionName) (versionCode $($Meta.VersionCode))"
Write-Info "构建类型   : $BuildType"
Write-Info "资源目录   : $ResourceDir"
Write-Info "uni-app 根 : $UniAppRoot"
Write-Info "离线 SDK   : $SdkRoot"

$issues = New-Object System.Collections.Generic.List[string]
$warns  = New-Object System.Collections.Generic.List[string]

# ---------------------------------------------------------------------------
# 1. JDK
# ---------------------------------------------------------------------------
Write-Info "检查 JDK..."
if (-not $env:JAVA_HOME) {
    $javaCmd = Get-Command java -ErrorAction SilentlyContinue
    if ($javaCmd) {
        $guessHome = Split-Path -Parent (Split-Path -Parent $javaCmd.Source)
        if (Test-Path (Join-Path $guessHome 'bin\javac.exe')) { $env:JAVA_HOME = $guessHome }
    }
}
$javac = $null
if ($env:JAVA_HOME) { $javac = Join-Path $env:JAVA_HOME 'bin\javac.exe' }
if (-not $javac -or -not (Test-Path -LiteralPath $javac)) {
    $jc = Get-Command javac -ErrorAction SilentlyContinue
    if ($jc) { $javac = $jc.Source }
}
if (-not $javac -or -not (Test-Path -LiteralPath $javac)) {
    $issues.Add("未找到 JDK（需要 javac）。请安装 JDK 17 并设置 JAVA_HOME。当前机器曾检测到 Temurin 17 典型路径：C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot")
} else {
    $javaVer = & $javac -version 2>&1 | Out-String
    Write-Info "  JAVA_HOME = $env:JAVA_HOME"
    Write-Info "  javac     = $($javaVer.Trim())"
    if ($javaVer -notmatch '17|18|19|20|21') {
        $warns.Add("当前 JDK 可能不是 17+。HBuilderX 4.81+ 离线 SDK（AGP 8.x）通常需要 JDK 17。")
    }
}

# ---------------------------------------------------------------------------
# 2. Android SDK
# ---------------------------------------------------------------------------
Write-Info "检查 Android SDK..."
$sdkCandidates = @(
    $AndroidSdk,
    $env:ANDROID_HOME,
    $env:ANDROID_SDK_ROOT,
    (Join-Path $env:LOCALAPPDATA 'Android\Sdk'),
    (Join-Path $env:USERPROFILE 'AppData\Local\Android\Sdk')
) | Where-Object { $_ } | Select-Object -Unique

$ResolvedAndroidSdk = $null
foreach ($c in $sdkCandidates) {
    if (Test-Path -LiteralPath (Join-Path $c 'platforms')) { $ResolvedAndroidSdk = (Resolve-Path -LiteralPath $c).Path; break }
}
if (-not $ResolvedAndroidSdk) {
    $issues.Add("未找到 Android SDK。请安装 platforms / build-tools / platform-tools，并设置 ANDROID_HOME。默认查找路径：%LOCALAPPDATA%\Android\Sdk")
} else {
    $AndroidSdk = $ResolvedAndroidSdk
    $env:ANDROID_HOME = $AndroidSdk
    $env:ANDROID_SDK_ROOT = $AndroidSdk
    Write-Info "  ANDROID_HOME = $AndroidSdk"
    $platforms = @(Get-ChildItem -LiteralPath (Join-Path $AndroidSdk 'platforms') -Directory -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Name)
    $buildTools = @(Get-ChildItem -LiteralPath (Join-Path $AndroidSdk 'build-tools') -Directory -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Name)
    $adb = Join-Path $AndroidSdk 'platform-tools\adb.exe'
    Write-Info "  platforms    = $($platforms -join ', ')"
    Write-Info "  build-tools  = $($buildTools -join ', ')"
    Write-Info "  adb          = $(if (Test-Path $adb) { $adb } else { '未找到' })"
    if ($platforms.Count -eq 0) { $issues.Add("Android SDK 的 platforms 目录为空，请用 sdkmanager 安装 android platform。") }
    if ($buildTools.Count -eq 0) { $issues.Add("Android SDK 的 build-tools 目录为空，请用 sdkmanager 安装 build-tools。") }
}

# ---------------------------------------------------------------------------
# 3. 资源目录
# ---------------------------------------------------------------------------
Write-Info "检查本地打包资源..."
$wwwManifestPath = Join-Path $ResourceDir 'www\manifest.json'
if (-not (Test-Path -LiteralPath $ResourceDir)) {
    $issues.Add("资源目录不存在：$ResourceDir`n  请在 HBuilderX 中打开本项目，执行：发行 → 原生 App-本地打包 → 生成本地打包 App 资源。")
} elseif (-not (Test-Path -LiteralPath $wwwManifestPath)) {
    $issues.Add("资源目录里没有 www\manifest.json：$ResourceDir`n  请重新在 HBuilderX 里生成本地打包 App 资源（需与离线 SDK 版本一致，当前资源 compiler 为 5.34）。")
} else {
    $size = (Get-ChildItem -LiteralPath $ResourceDir -Recurse -File | Measure-Object -Property Length -Sum).Sum
    Write-Info (("  资源正常，约 {0:N1} MB（含 www\manifest.json）" -f ($size / 1MB)))
    if (-not (Test-Path -LiteralPath (Join-Path $ResourceDir 'dcloud_control.xml'))) {
        Write-Info "  资源包根目录没有 dcloud_control.xml（HBuilderX 导出常见情况），脚本会在离线工程里自动生成。"
    }
}

# ---------------------------------------------------------------------------
# 4. DCloud 离线 SDK
# ---------------------------------------------------------------------------
Write-Info "检查 DCloud Android 离线 SDK..."
function Find-IntegrateDir([string]$Root) {
    if (-not (Test-Path -LiteralPath $Root)) { return $null }
    $name = Split-Path -Leaf $Root
    if ($name -eq 'HBuilder-Integrate-AS') { return (Resolve-Path -LiteralPath $Root).Path }
    $direct = Join-Path $Root 'HBuilder-Integrate-AS'
    if (Test-Path -LiteralPath $direct) { return (Resolve-Path -LiteralPath $direct).Path }
    $found = Get-ChildItem -LiteralPath $Root -Directory -Recurse -Depth 3 -Filter 'HBuilder-Integrate-AS' -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if ($found) { return $found.FullName }
    return $null
}

$IntegrateDir = Find-IntegrateDir $SdkRoot
$ControlXml = $null
$ModuleDir = $null
$AppsDir = $null
$GradleW = $null

if (-not $IntegrateDir) {
    $issues.Add(@"
未找到 DCloud Android 离线 SDK（缺少 HBuilder-Integrate-AS）。
这是本地打 APK 的必需组件，官方不提供可再分发的打包引擎，需要你自行下载：

  1. 打开：https://nativesupport.dcloud.net.cn/AppDocs/download/android.html
  2. 下载与 HBuilderX / 资源编译版本一致的正式版：
       HBuilderX 5.34.2026102909  →  Android 离线 SDK 5.34.2026102909
     （本机 HBuilderX cli 版本与资源包 compilerVersion 均为 5.34）
  3. 解压到：$DefaultSdkRoot
     也可以解压到任意目录，然后：
       .\build-apk.ps1 -SdkRoot "你的解压目录"
     或设置环境变量 DCLOUD_SDK。
  4. 解压后应能看到：
       <SDK根>\HBuilder-Integrate-AS\gradlew.bat
       <SDK根>\HBuilder-Integrate-AS\simpleDemo\src\main\assets\data\dcloud_control.xml
       <SDK根>\SDK\libs\          （aar 库）
  5. 在 https://dev.dcloud.net.cn/ 为应用 __UNI__64610E7 申请「离线打包 AppKey」，
     写入 keystore.properties 的 appKey= 或用 -AppKey 传入。

说明：本机没有现成的离线打包工程；HBuilderX 云打包已经可以出 APK，
但命令行本地打包必须使用上述官方离线 SDK。
"@)
} else {
    Write-Info "  工程目录 = $IntegrateDir"
    $GradleW = Join-Path $IntegrateDir 'gradlew.bat'
    if (-not (Test-Path -LiteralPath $GradleW)) {
        $issues.Add("在 $IntegrateDir 未找到 gradlew.bat，离线 SDK 不完整。")
    }
    $ControlXml = Get-ChildItem -LiteralPath $IntegrateDir -Recurse -Filter 'dcloud_control.xml' -ErrorAction SilentlyContinue |
        Where-Object { $_.FullName -match 'src\\main\\assets\\data\\dcloud_control\.xml$' } |
        Select-Object -First 1 -ExpandProperty FullName
    if (-not $ControlXml) {
        $issues.Add("未找到 src\main\assets\data\dcloud_control.xml，请确认下载的是完整 Android 离线 SDK。")
    } else {
        $ModuleDir = $ControlXml -replace '\\src\\main\\assets\\data\\dcloud_control\.xml$', ''
        $AppsDir = Join-Path $ModuleDir 'src\main\assets\apps'
        Write-Info "  应用模块 = $ModuleDir"
        Write-Info "  控制文件 = $ControlXml"
    }
}

# 若已有工程，比对 compileSdk / build-tools 与本机 SDK
if ($ModuleDir -and $AndroidSdk) {
    $gradleFile = Join-Path $ModuleDir 'build.gradle'
    if (Test-Path -LiteralPath $gradleFile) {
        $g = Get-Content -LiteralPath $gradleFile -Raw
        $needPlatform = $null
        $needBuildTools = $null
        if ($g -match 'compileSdk(?:Version)?\s+(\d+)') { $needPlatform = $matches[1] }
        if ($g -match 'buildToolsVersion\s+"([^"]+)"') { $needBuildTools = $matches[1] }
        if ($needPlatform) {
            Write-Info "  工程 compileSdk = $needPlatform"
            $platDir = Join-Path $AndroidSdk "platforms\android-$needPlatform"
            if (-not (Test-Path -LiteralPath $platDir)) {
                $issues.Add("离线工程需要 platforms;android-$needPlatform，本机没有。安装：`n  `"$AndroidSdk\cmdline-tools\latest\bin\sdkmanager.bat`" `"platforms;android-$needPlatform`"")
            }
        }
        if ($needBuildTools) {
            Write-Info "  工程 buildTools = $needBuildTools"
            $btDir = Join-Path $AndroidSdk "build-tools\$needBuildTools"
            if (-not (Test-Path -LiteralPath $btDir)) {
                $issues.Add("离线工程需要 build-tools;$needBuildTools，本机没有。安装：`n  `"$AndroidSdk\cmdline-tools\latest\bin\sdkmanager.bat`" `"build-tools;$needBuildTools`"")
            }
        }
    }
} elseif ($AndroidSdk) {
    $platforms = @(Get-ChildItem -LiteralPath (Join-Path $AndroidSdk 'platforms') -Directory -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Name)
    if ($platforms -notcontains 'android-35' -and $platforms -notcontains 'android-36') {
        $warns.Add(@"
本机目前只有：$($platforms -join ', ')。HBuilderX 4.81+ 官方离线 SDK 通常要求 compileSdk 36 / build-tools 36.0.0。
拿到离线 SDK 后再运行 .\build-apk.ps1 -Check 可精确检测。若缺失，可执行：
  & "$AndroidSdk\cmdline-tools\latest\bin\sdkmanager.bat" "platforms;android-36" "build-tools;36.0.0"
"@.Trim())
    }
}

# ---------------------------------------------------------------------------
# 5. 签名（release 必需；debug 若已配置证书则同样使用，以匹配 DCloud AppKey）
# ---------------------------------------------------------------------------
if ($BuildType -eq 'release') {
    if (-not $Keystore -or -not (Test-Path -LiteralPath $Keystore)) {
        $issues.Add(@"
release 构建需要签名证书。请复制 keystore.properties.example 为 keystore.properties 并填写：
  storeFile / storePassword / keyAlias / keyPassword
或通过 -Keystore / -KeystorePassword / -KeyAlias / -KeyPassword 传入。
不要把证书和口令提交到 Git。debug 包可直接：.\build-apk.ps1 -BuildType debug
"@.Trim())
    } elseif (-not $KeystorePassword -or -not $KeyAlias) {
        $issues.Add("已指定证书，但缺少 storePassword 或 keyAlias。请写入 keystore.properties。")
    }
}
if ($Keystore -and (Test-Path -LiteralPath $Keystore) -and -not $KeyPassword) {
    $KeyPassword = $KeystorePassword
}

# AppKey 提醒（不作为硬失败，未配置时部分基座会弹校验失败或无法使用）
if (-not $AppKey) {
    $warns.Add("未配置 DCloud 离线打包 AppKey。3.1.10 之后离线包通常需要它。请到 https://dev.dcloud.net.cn/ 申请，并写入 keystore.properties 的 appKey= 或使用 -AppKey。")
}

# ---------------------------------------------------------------------------
# 汇总检查结果
# ---------------------------------------------------------------------------
foreach ($w in $warns) { Write-Warn2 $w }
if ($issues.Count -gt 0) {
    Write-Host "------------------------------------------------------------" -ForegroundColor Red
    Write-Err2 "环境检查未通过（$($issues.Count) 项）："
    $i = 1
    foreach ($it in $issues) {
        Write-Host ""
        Write-Host "[$i] $it"
        $i++
    }
    Write-Host ""
    exit 1
}

if ($Check) {
    Write-Host "------------------------------------------------------------" -ForegroundColor Green
    Write-Info "环境检查通过（-Check 模式，未执行构建）。"
    Write-Info "下一步：.\build-apk.ps1                # debug"
    Write-Info "        .\build-apk.ps1 -BuildType release"
    Write-Info "产物将复制到：$OutputDir"
    exit 0
}

if (-not $ModuleDir -or -not $ControlXml -or -not $GradleW) {
    Fail "离线 SDK 工程信息不完整，无法构建。"
}

# ---------------------------------------------------------------------------
# 6. 拷贝资源
# ---------------------------------------------------------------------------
Write-Info "拷贝 App 资源到 assets\apps\$($Meta.AppId) ..."
New-Item -ItemType Directory -Force -Path $AppsDir | Out-Null
$destApp = Join-Path $AppsDir $Meta.AppId
if (Test-Path -LiteralPath $destApp) { Remove-Item -LiteralPath $destApp -Recurse -Force }
Copy-Item -LiteralPath $ResourceDir -Destination $destApp -Recurse -Force
if (-not (Test-Path -LiteralPath (Join-Path $destApp 'www\manifest.json'))) {
    Fail "资源拷贝后未找到 $destApp\www\manifest.json"
}

# ---------------------------------------------------------------------------
# 7. 写 dcloud_control.xml
# ---------------------------------------------------------------------------
Write-Info "写入 dcloud_control.xml (appid=$($Meta.AppId), appver=$($Meta.VersionName))"
$control = @"
<?xml version="1.0" encoding="utf-8"?>
<hbuilder>
    <apps>
        <app appid="$($Meta.AppId)" appver="$($Meta.VersionName)"/>
    </apps>
</hbuilder>
"@
$utf8NoBom = New-Object System.Text.UTF8Encoding $false
[System.IO.File]::WriteAllText($ControlXml, $control.Trim() + "`n", $utf8NoBom)

# ---------------------------------------------------------------------------
# 8. local.properties
# ---------------------------------------------------------------------------
$localProps = Join-Path $IntegrateDir 'local.properties'
    $escapedSdk = $AndroidSdk.Replace('\', '\\').Replace(':', '\:')
Write-Info "配置 local.properties -> $AndroidSdk"
$lpLines = @()
if (Test-Path -LiteralPath $localProps) {
    $lpLines = Get-Content -LiteralPath $localProps | Where-Object { $_ -notmatch '^\s*sdk\.dir\s*=' }
}
$lpLines += "sdk.dir=$escapedSdk"
[System.IO.File]::WriteAllText($localProps, (($lpLines | ForEach-Object { $_.TrimEnd() }) -join "`n") + "`n", $utf8NoBom)

# ---------------------------------------------------------------------------
# 9. 如模块 libs 为空则从 SDK/libs 复制 aar
# ---------------------------------------------------------------------------
$moduleLibs = Join-Path $ModuleDir 'libs'
$sdkLibCandidates = @(
    (Join-Path $SdkRoot 'SDK\libs'),
    (Join-Path (Split-Path $IntegrateDir -Parent) 'SDK\libs'),
    (Join-Path $IntegrateDir 'SDK\libs')
)
$existingAars = @()
if (Test-Path -LiteralPath $moduleLibs) {
    $existingAars = @(Get-ChildItem -LiteralPath $moduleLibs -Filter '*.aar' -ErrorAction SilentlyContinue)
}
if ($existingAars.Count -eq 0) {
    $copied = $false
    foreach ($libDir in $sdkLibCandidates) {
        if (Test-Path -LiteralPath $libDir) {
            New-Item -ItemType Directory -Force -Path $moduleLibs | Out-Null
            Copy-Item -Path (Join-Path $libDir '*.aar') -Destination $moduleLibs -Force -ErrorAction SilentlyContinue
            Write-Info "已从 $libDir 复制 aar 到 $moduleLibs"
            $copied = $true
            break
        }
    }
    if (-not $copied) { Write-Warn2 "未找到 SDK\libs 下的 aar。若 Gradle 构建报缺库，请按官方文档把基础 aar 拷到模块 libs。" }
}

# ---------------------------------------------------------------------------
# 10. 应用名、版本、包名、AppKey
# ---------------------------------------------------------------------------
$stringsXml = Get-ChildItem -LiteralPath (Join-Path $ModuleDir 'src\main\res') -Recurse -Filter 'strings.xml' -ErrorAction SilentlyContinue |
    Select-Object -First 1 -ExpandProperty FullName
if ($stringsXml -and $Meta.AppName) {
    $sx = [System.IO.File]::ReadAllText($stringsXml)
    if ($sx -match '<string name="app_name">[^<]*</string>') {
        $sx2 = [regex]::Replace($sx, '<string name="app_name">[^<]*</string>', "<string name=`"app_name`">$($Meta.AppName)</string>")
        [System.IO.File]::WriteAllText($stringsXml, $sx2, $utf8NoBom)
        Write-Info "已更新 app_name = $($Meta.AppName)"
    }
}

$gradleFile = Join-Path $ModuleDir 'build.gradle'
if (Test-Path -LiteralPath $gradleFile) {
    $g = [System.IO.File]::ReadAllText($gradleFile)
    $orig = $g
    if ($Meta.VersionCode) {
        $g = [regex]::Replace($g, 'versionCode\s+\d+', "versionCode $($Meta.VersionCode)")
    }
    if ($Meta.VersionName) {
        $g = [regex]::Replace($g, 'versionName\s+"[^"]*"', "versionName `"$($Meta.VersionName)`"")
    }
    if ($PackageName) {
        $g = [regex]::Replace($g, 'applicationId\s+"[^"]*"', "applicationId `"$PackageName`"")
        Write-Info "已设置 applicationId = $PackageName"
    }
    if ($g -ne $orig) {
        [System.IO.File]::WriteAllText($gradleFile, $g, $utf8NoBom)
        Write-Info "已更新 build.gradle 版本信息：$($Meta.VersionName) ($($Meta.VersionCode))"
    }
}

if ($AppKey) {
    $manifestXml = Join-Path $ModuleDir 'src\main\AndroidManifest.xml'
    if (Test-Path -LiteralPath $manifestXml) {
        $mx = [System.IO.File]::ReadAllText($manifestXml)
        if ($mx -match 'android:name="dcloud_appkey"') {
            $mx2 = [regex]::Replace($mx,
                '(android:name="dcloud_appkey"\s+android:value=")[^"]*(")',
                '${1}' + $AppKey + '${2}')
            if ($mx2 -eq $mx) {
                $mx2 = [regex]::Replace($mx,
                    '(android:value=")[^"]*("\s+android:name="dcloud_appkey")',
                    '${1}' + $AppKey + '${2}')
            }
            $mx = $mx2
        } else {
            $meta = "        <meta-data android:name=`"dcloud_appkey`" android:value=`"$AppKey`" />`r`n    </application>"
            if ($mx -match '</application>') {
                $mx = [regex]::Replace($mx, '</application>', $meta, 1)
            } else {
                Write-Warn2 "AndroidManifest.xml 中未找到 </application>，请手动写入 dcloud_appkey。"
            }
        }
        [System.IO.File]::WriteAllText($manifestXml, $mx, $utf8NoBom)
        Write-Info "已写入 dcloud_appkey（值已隐藏）"
    }
}

# 将 uni-app manifest.json 中已声明、但离线 SDK 工程缺少的 CAMERA 权限补进 AndroidManifest（相册选图不受影响，拍照需要）。
$manifestXmlForPerm = Join-Path $ModuleDir 'src\main\AndroidManifest.xml'
if (Test-Path -LiteralPath $manifestXmlForPerm) {
    $mxp = [System.IO.File]::ReadAllText($manifestXmlForPerm)
    if ($mxp -notmatch 'android\.permission\.CAMERA') {
        $cam = "    <uses-permission android:name=`"android.permission.CAMERA`" />`r`n"
        if ($mxp -match '<application\b') {
            $mxp2 = [regex]::Replace($mxp, '(?=<application\b)', $cam, 1)
            [System.IO.File]::WriteAllText($manifestXmlForPerm, $mxp2, $utf8NoBom)
            Write-Info "已补写 Android 权限 CAMERA"
        } else {
            Write-Warn2 "AndroidManifest.xml 中未找到 <application>，未写入 CAMERA 权限。"
        }
    } else {
        Write-Info "AndroidManifest 已包含 CAMERA 权限"
    }
}

# ---------------------------------------------------------------------------
# 11. Gradle 构建
# ---------------------------------------------------------------------------
$task = if ($BuildType -eq 'release') { 'assembleRelease' } else { 'assembleDebug' }
Write-Info "开始 Gradle $task （首次会下载 Gradle 与依赖，需要联网，可能较久）"
$gradleArgs = @($task, '--no-daemon')
$useConfiguredSigning = (
    $Keystore -and (Test-Path -LiteralPath $Keystore) -and
    $KeystorePassword -and $KeyAlias
)
if ($useConfiguredSigning) {
    if (-not $KeyPassword) { $KeyPassword = $KeystorePassword }
    $ksPath = (Resolve-Path -LiteralPath $Keystore).Path
    $gradleArgs += "-Pandroid.injected.signing.store.file=$ksPath"
    $gradleArgs += "-Pandroid.injected.signing.store.password=$KeystorePassword"
    $gradleArgs += "-Pandroid.injected.signing.key.alias=$KeyAlias"
    $gradleArgs += "-Pandroid.injected.signing.key.password=$KeyPassword"
    Write-Info "已使用配置的签名证书（alias=$KeyAlias, storeFile=$ksPath）"
}

$oldEap = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
Push-Location $IntegrateDir
try {
    & $GradleW @gradleArgs
    $gradleExit = $LASTEXITCODE
} finally {
    Pop-Location
    $ErrorActionPreference = $oldEap
}
if ($gradleExit -ne 0) {
    Fail "Gradle 构建失败（退出码 $gradleExit）。请向上滚动查看错误。常见原因：缺 platform/build-tools、缺 App 基础 aar、JDK 版本不匹配、未接受 Android SDK 许可证。"
}

# ---------------------------------------------------------------------------
# 12. 收集并复制 APK
# ---------------------------------------------------------------------------
$apkRoot = Join-Path $ModuleDir "build\outputs\apk\$BuildType"
$apks = @()
if (Test-Path -LiteralPath $apkRoot) {
    $apks = @(Get-ChildItem -LiteralPath $apkRoot -Recurse -Filter '*.apk' | Sort-Object LastWriteTime -Descending)
}
if ($apks.Count -eq 0) {
    $apks = @(Get-ChildItem -LiteralPath (Join-Path $ModuleDir 'build\outputs\apk') -Recurse -Filter '*.apk' -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending)
}
if ($apks.Count -eq 0) {
    Fail "构建结束但没有找到 APK，请检查 $ModuleDir\build\outputs\apk"
}

$srcApk = $apks[0].FullName
New-Item -ItemType Directory -Force -Path $OutputDir | Out-Null
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$safeName = ($Meta.AppName -replace '[\\/:*?"<>|]', '_')
$destApk = Join-Path $OutputDir ("{0}-{1}-{2}-{3}.apk" -f $safeName, $Meta.VersionName, $BuildType, $stamp)
Copy-Item -LiteralPath $srcApk -Destination $destApk -Force

Write-Host "============================================================" -ForegroundColor Green
Write-Info "构建成功"
Write-Info "Gradle 产物 : $srcApk"
Write-Info "已复制到    : $destApk"
Write-Info "安装命令    : `"$AndroidSdk\platform-tools\adb.exe`" install -r `"$destApk`""
Write-Host "============================================================" -ForegroundColor Green

if ($Install) {
    $adb = Join-Path $AndroidSdk 'platform-tools\adb.exe'
    if (-not (Test-Path -LiteralPath $adb)) { Fail "未找到 adb：$adb" }
    Write-Info "正在安装到设备..."
    & $adb install -r $destApk
    if ($LASTEXITCODE -ne 0) { Fail "adb install 失败（退出码 $LASTEXITCODE）。请确认手机已连接并开启 USB 调试。" }
    Write-Info "安装完成。"
}
