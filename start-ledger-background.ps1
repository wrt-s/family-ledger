# 家庭账本后端后台启动器。由任务计划在用户登录后以隐藏窗口运行，也可手动：
#   powershell.exe -NoProfile -ExecutionPolicy Bypass -File "D:\me\family-ledger\start-ledger-background.ps1"
# 可选：-Stop 仅结束占用 8090 的账本进程。不要把密钥写进日志。
param(
    [switch]$Stop
)

$ErrorActionPreference = 'Continue'
$Root = 'D:\me\family-ledger'
$JavaHomeBin = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot\bin'
$Javaw = Join-Path $JavaHomeBin 'javaw.exe'
$Java = Join-Path $JavaHomeBin 'java.exe'
$AvatarJar = Join-Path $Root 'ledger-app\target\ledger-app-0.0.1-SNAPSHOT-avatar.jar'
$ThinJarName = 'ledger-app-0.0.1-SNAPSHOT.jar'
$Port = 8090
$Log = Join-Path $env:TEMP 'ledger-8090.log'
$HealthUrl = 'http://127.0.0.1:8090/'

function Write-Log {
    param([string]$Message)
    $line = '{0:yyyy-MM-dd HH:mm:ss} [launcher] {1}' -f (Get-Date), $Message
    # 与 java 的 1>> 日志共用同一文件，必须允许共享写入。
    try {
        $fs = [System.IO.File]::Open($Log, [IO.FileMode]::Append, [IO.FileAccess]::Write, [IO.FileShare]::ReadWrite)
        try {
            $sw = New-Object System.IO.StreamWriter($fs, (New-Object System.Text.UTF8Encoding $false))
            $sw.WriteLine($line)
            $sw.Flush()
            $sw.Dispose()
        } catch {
            $fs.Dispose()
            throw
        }
    } catch {
        # 日志写入失败不影响启动判断
    }
    Write-Host $line
}

function Get-ListenPids {
    param([int]$PortNumber)
    $ids = New-Object System.Collections.Generic.List[int]
    try {
        $conns = Get-NetTCPConnection -LocalPort $PortNumber -State Listen -ErrorAction SilentlyContinue
        foreach ($c in @($conns)) {
            if ($c.OwningProcess -and -not $ids.Contains([int]$c.OwningProcess)) {
                [void]$ids.Add([int]$c.OwningProcess)
            }
        }
    } catch { }
    if ($ids.Count -eq 0) {
        $rows = netstat -ano
        foreach ($row in $rows) {
            if ($row -match (':{0}\s+\S+\s+\S+\s+LISTENING\s+(\d+)\s*$' -f $PortNumber) -or
                $row -match (':{0}\s+.+\s+LISTENING\s+(\d+)\s*$' -f $PortNumber)) {
                $pidVal = [int]$Matches[1]
                if ($pidVal -gt 0 -and -not $ids.Contains($pidVal)) { [void]$ids.Add($pidVal) }
            }
        }
    }
    return @($ids)
}

function Get-CommandLine {
    param([int]$ProcessId)
    try {
        $p = Get-CimInstance Win32_Process -Filter "ProcessId=$ProcessId" -ErrorAction SilentlyContinue
        if ($p) { return [string]$p.CommandLine }
    } catch { }
    return $null
}

function Test-IsLedgerCommand {
    param([string]$CommandLine)
    if ([string]::IsNullOrWhiteSpace($CommandLine)) { return $false }
    return ($CommandLine -match 'ledger-app' -or $CommandLine -match 'family-ledger')
}

function Get-HealthStatus {
    try {
        $r = Invoke-WebRequest -Uri $HealthUrl -UseBasicParsing -TimeoutSec 5
        return [int]$r.StatusCode
    } catch {
        $resp = $_.Exception.Response
        if ($resp -and $resp.StatusCode) {
            return [int]$resp.StatusCode
        }
        return $null
    }
}

function Load-KeyLengthAndSetEnv {
    # 只把密钥放进当前进程环境，供子进程继承；不写日志、不写主机输出。
    $path = Join-Path $Root '.env.local'
    $len = 0
    $loaded = $false
    if (Test-Path -LiteralPath $path) {
        $lines = Get-Content -LiteralPath $path -Encoding UTF8
        foreach ($x in $lines) {
            if ($x -match '^DEEPSEEK_API_KEY=(.*)$') {
                $val = $Matches[1].Trim()
                if ($val.Length -gt 0) {
                    $env:DEEPSEEK_API_KEY = $val
                    $len = $val.Length
                    $loaded = $true
                }
                break
            }
        }
    }
    return @{ Loaded = $loaded; Length = $len }
}

if ($Stop) {
    $pids = Get-ListenPids -PortNumber $Port
    if ($pids.Count -eq 0) {
        Write-Log "停止：端口 $Port 没有监听进程。"
        exit 0
    }
    $stopped = 0
    foreach ($pidVal in $pids) {
        $cmd = Get-CommandLine -ProcessId $pidVal
        if (Test-IsLedgerCommand -CommandLine $cmd) {
            try {
                Stop-Process -Id $pidVal -Force -ErrorAction Stop
                Write-Log "已结束账本进程 PID $pidVal"
                $stopped++
            } catch {
                Write-Log "结束 PID $pidVal 失败：$($_.Exception.Message)"
                exit 1
            }
        } else {
            Write-Log "停止：PID $pidVal 占用 $Port，但不是账本进程，未结束。"
            exit 1
        }
    }
    if ($stopped -eq 0) {
        Write-Log "停止：未找到可结束的账本进程。"
        exit 1
    }
    exit 0
}

if (-not (Test-Path -LiteralPath $Root)) {
    Write-Log "错误：项目目录不存在 $Root"
    exit 1
}

Set-Location -LiteralPath $Root

$listenPids = Get-ListenPids -PortNumber $Port
if ($listenPids.Count -gt 0) {
    $ledgerFound = $false
    foreach ($pidVal in $listenPids) {
        $cmd = Get-CommandLine -ProcessId $pidVal
        $isLedger = Test-IsLedgerCommand -CommandLine $cmd
        if ($isLedger) { $ledgerFound = $true }
        $status = Get-HealthStatus
        $statusText = if ($null -ne $status) { [string]$status } else { 'unreachable' }
        Write-Log ("端口 {0} 已由 PID {1} 监听（账本进程={2}，HTTP={3}），跳过启动。" -f $Port, $pidVal, $isLedger, $statusText)
    }
    if ($ledgerFound) { exit 0 }
    Write-Log "端口 $Port 已被其他进程占用，不启动第二个实例。"
    exit 2
}

$exe = $null
if (Test-Path -LiteralPath $Javaw) { $exe = $Javaw }
elseif (Test-Path -LiteralPath $Java) { $exe = $Java }
else {
    Write-Log "错误：找不到 Java：$Javaw"
    exit 1
}

if (-not (Test-Path -LiteralPath $AvatarJar)) {
    Write-Log "错误：找不到完整包 $AvatarJar ，拒绝使用瘦包 $ThinJarName"
    exit 1
}
$jarItem = Get-Item -LiteralPath $AvatarJar
if ($jarItem.Length -lt 10MB) {
    Write-Log ("错误：{0} 大小 {1} 字节过小，不像完整包，已放弃启动。" -f $AvatarJar, $jarItem.Length)
    exit 1
}

$keyInfo = Load-KeyLengthAndSetEnv
if ($keyInfo.Loaded) {
    Write-Log ("已从 .env.local 加载模型密钥（长度={0}，值已隐藏）" -f $keyInfo.Length)
} else {
    Write-Log "未加载模型密钥，一句话记账会走本地规则解析。请检查 .env.local"
}

Write-Log ("准备后台启动：exe={0} jar={1} size={2} port={3}" -f $exe, $AvatarJar, $jarItem.Length, $Port)

$cmdExe = Join-Path $env:SystemRoot 'System32\cmd.exe'
# 密钥只通过环境变量传给子进程，不出现在命令行，也不写入日志。
$arg = '/c ""{0}" -jar "{1}" --server.port={2} 1>>"{3}" 2>&1"' -f $exe, $AvatarJar, $Port, $Log
try {
    $proc = Start-Process -FilePath $cmdExe -ArgumentList $arg -WorkingDirectory $Root -WindowStyle Hidden -PassThru
} catch {
    Write-Log "启动失败：$($_.Exception.Message)"
    exit 1
}
if (-not $proc) {
    Write-Log "启动失败：Start-Process 未返回进程。"
    exit 1
}
Write-Log ("已拉起隐藏进程 PID {0}，等待端口就绪…" -f $proc.Id)

$deadline = (Get-Date).AddSeconds(75)
$ready = $false
$lastStatus = $null
while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 2
    $nowPids = Get-ListenPids -PortNumber $Port
    $lastStatus = Get-HealthStatus
    if ($nowPids.Count -gt 0 -and $null -ne $lastStatus) {
        $ready = $true
        break
    }
    # 启动器 cmd 若已退出且端口仍空，则启动失败
    try {
        $alive = Get-Process -Id $proc.Id -ErrorAction SilentlyContinue
        if (-not $alive -and $nowPids.Count -eq 0) {
            Write-Log ("后台进程已退出，退出码={0}，端口仍空。请查看日志 {1}" -f $proc.ExitCode, $Log)
            exit 1
        }
    } catch { }
}

if ($ready) {
    $listen = (Get-ListenPids -PortNumber $Port) -join ','
    Write-Log ("启动完成：监听 PID={0} HTTP={1}" -f $listen, $lastStatus)
    exit 0
}

Write-Log ("等待超时：HTTP={0} 日志={1}" -f $(if ($null -ne $lastStatus) { $lastStatus } else { 'unreachable' }), $Log)
exit 1