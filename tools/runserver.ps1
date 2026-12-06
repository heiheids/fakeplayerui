# 后台启动 loom runServer（独立进程用）：固定 JDK25 + 日志落盘
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-25.0.3.9-hotspot"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
& .\gradlew.bat runServer --console=plain *> (Join-Path $root "_analysis\runserver_out.txt")