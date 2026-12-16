# AI-ERP 可重复构建脚本（A06）
# 用法： .\scripts\build.ps1 [-SkipTests] [-Clean]
#
# 设计目标（对应流程文件 §3 步骤 0.2）：
#   1. 不依赖开发者机器上的隐藏配置
#   2. 密钥只从环境变量/.env 注入，不出现在命令行
#   3. 从干净状态可完整执行 Flyway 迁移
param(
    [switch]$SkipTests,
    [switch]$Clean
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent

# ---- 加载本地环境变量（.env 仅本机，已 gitignore）----
$envFile = Join-Path $root '.env'
if (Test-Path $envFile) {
    Get-Content $envFile | Where-Object { $_ -match '^\s*[A-Za-z_][A-Za-z0-9_]*\s*=' } | ForEach-Object {
        $k, $v = $_ -split '=', 2
        if (-not [Environment]::GetEnvironmentVariable($k.Trim())) {
            [Environment]::SetEnvironmentVariable($k.Trim(), $v.Trim(), 'Process')
        }
    }
    Write-Host '[env] 已加载 .env' -ForegroundColor DarkGray
} else {
    Write-Host '[env] 未找到 .env（构建本身不需要，但运行期需要 JWT_SECRET）' -ForegroundColor Yellow
}

if ($env:JAVA_HOME) {
    if (-not (Test-Path (Join-Path $env:JAVA_HOME 'bin\java.exe'))) {
        throw "JAVA_HOME 指向的目录没有 bin\java.exe：$env:JAVA_HOME"
    }
    $env:Path = "$($env:JAVA_HOME)\bin;$env:Path"
} elseif (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    throw '未找到 Java，请安装 JDK 17 并设置 JAVA_HOME 或加入 PATH'
}
if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    $mvnHome = if ($env:MAVEN_HOME) { $env:MAVEN_HOME } else { $env:M2_HOME }
    if ($mvnHome -and (Test-Path (Join-Path $mvnHome 'bin\mvn.cmd'))) {
        $env:Path = "$(Join-Path $mvnHome 'bin');$env:Path"
    }
}
if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    throw '未找到 Maven，请安装 Maven 3.9+ 并加入 PATH，或设置 MAVEN_HOME'
}

Write-Host "[build] JAVA_HOME=$($env:JAVA_HOME)" -ForegroundColor DarkGray
Write-Host "[build] mvn=$((Get-Command mvn).Name)" -ForegroundColor DarkGray

if ($Clean) {
    Write-Host '[build] mvn clean...' -ForegroundColor Yellow
    mvn -B -q clean
    if ($LASTEXITCODE -ne 0) { throw 'clean 失败' }
}

Write-Host '[build] 编译...' -ForegroundColor Yellow
mvn -B -q compile
if ($LASTEXITCODE -ne 0) { throw 'compile 失败' }
Write-Host '[build] 编译通过' -ForegroundColor Green

if ($SkipTests) {
    Write-Host '[build] 跳过测试（-SkipTests）' -ForegroundColor Yellow
} else {
    Write-Host '[build] 运行测试...' -ForegroundColor Yellow
    mvn -B test
    if ($LASTEXITCODE -ne 0) { throw '测试失败，构建中止' }
    Write-Host '[build] 测试通过' -ForegroundColor Green
}

Write-Host '[build] 打包...' -ForegroundColor Yellow
mvn -B -q -DskipTests package
if ($LASTEXITCODE -ne 0) { throw 'package 失败' }

$jar = Get-ChildItem "$root\target\*.jar" -ErrorAction SilentlyContinue |
       Where-Object { $_.Name -notlike '*.original' } | Select-Object -First 1
if ($jar) {
    Write-Host "[build] 制品: $($jar.Name)  $([math]::Round($jar.Length/1MB,2)) MB" -ForegroundColor Green
} else {
    throw '未找到构建产物 jar'
}

Write-Host ''
Write-Host '构建完成。运行： .\scripts\start-dev.ps1' -ForegroundColor Green
