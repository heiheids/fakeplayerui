# 备份脚本：每次修改源码前调用。
# 用法: pwsh tools/backup.ps1 -Operation "即将进行的操作描述"
# 行为: 1) 把当前源码打包为 backups\backup_<时间戳>.zip（排除 build/.gradle/_analysis/backups）
#       2) 在 <工程名>工程备份.txt 追加一行：时间 | 操作描述 | 备份包路径
param(
    [Parameter(Mandatory = $true)]
    [string]$Operation
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot          # 工程根目录（tools/ 的上一级）
$name = Split-Path -Leaf $root
$stamp = Get-Date -Format 'yyyyMMdd_HHmmss'
$zipDir = Join-Path $root 'backups'
$zipPath = Join-Path $zipDir "backup_$stamp.zip"
$logPath = Join-Path $root ($name + '工程备份.txt')

New-Item -ItemType Directory -Force -Path $zipDir | Out-Null

# 需要备份的内容（零碎文件也纳入管理：只备份工程本体，产物与缓存不备份）
$include = @('src', 'mappings', 'tools', 'build.gradle', 'settings.gradle',
    'gradle.properties', 'gradlew', 'gradlew.bat', 'gradle') |
    ForEach-Object { Join-Path $root $_ } | Where-Object { Test-Path $_ }

if (Test-Path $zipPath) { throw "备份文件已存在: $zipPath" }
tar -a -cf $zipPath -C $root (@('src', 'mappings', 'tools', 'build.gradle', 'settings.gradle',
        'gradle.properties', 'gradlew', 'gradlew.bat', 'gradle') |
        Where-Object { Test-Path (Join-Path $root $_) })

# 写备份日志（只用核心 cmdlet，兼容约束语言模式；PS7 的 utf8 默认无 BOM）
$line = "{0} | {1} | {2}" -f (Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $Operation, (Split-Path -Leaf $zipPath)
if (-not (Test-Path $logPath)) {
    Set-Content -Path $logPath -Value @("# $name 工程备份日志", "# 格式: 时间 | 操作描述 | 备份包") -Encoding utf8
}
Add-Content -Path $logPath -Value $line -Encoding utf8
Write-Output "backup ok: $zipPath"
Write-Output "log: $logPath"