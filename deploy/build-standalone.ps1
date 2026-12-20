# 织脉 · Weftiq 单 Jar 一体化交付打包脚本（Windows PowerShell）
# 产出：dist-standalone/weftiq-server.jar（已内嵌坐席工作台 SPA 与访客浮窗）+ dist-standalone/application.yml

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

Write-Host '[1/3] 构建坐席工作台与访客浮窗前端产物...'
Push-Location "$root\frontend\apps\console"
try {
    & .\node_modules\.bin\vite.cmd build
    if ($LASTEXITCODE -ne 0) { throw 'console 前端构建失败' }
} finally { Pop-Location }

Push-Location "$root\frontend\apps\widget"
try {
    & .\node_modules\.bin\vite.cmd build
    if ($LASTEXITCODE -ne 0) { throw 'widget 浮窗构建失败' }
} finally { Pop-Location }

Write-Host '[2/3] 使用 Maven standalone profile 打入前端静态资源并生成可执行 Jar...'
Push-Location "$root\backend"
try {
    & mvn -B package -Pstandalone -DskipTests
    if ($LASTEXITCODE -ne 0) { throw 'Maven 单 Jar 打包失败' }
} finally { Pop-Location }

Write-Host '[3/3] 整理交付产物至 dist-standalone/ ...'
$outDir = "$root\dist-standalone"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

$jarFile = Get-ChildItem "$root\backend\weftiq-server\target\weftiq-server-*.jar" |
    Where-Object { $_.Name -notlike '*.original' } |
    Select-Object -First 1
if (-not $jarFile) { throw '未找到生成的 weftiq-server Jar 文件' }

Copy-Item $jarFile.FullName "$outDir\weftiq-server.jar" -Force
$utf8NoBom = [System.Text.UTF8Encoding]::new($false)
$prodCfg = [System.IO.File]::ReadAllText("$root\deploy\application-prod.yml", $utf8NoBom) `
    -replace 'jdbc:mysql://mysql:3306', 'jdbc:mysql://127.0.0.1:3306' `
    -replace '/app/data/uploads', './data/uploads'
[System.IO.File]::WriteAllText("$outDir\application.yml", $prodCfg, $utf8NoBom)

Write-Host "打包完成！交付目录：$outDir"
Write-Host '  - weftiq-server.jar（含后端 API/WS + 工作台 SPA + /weftiq-widget.iife.js）'
Write-Host '  - application.yml（物理机配置文件，密钥通过环境变量注入）'
