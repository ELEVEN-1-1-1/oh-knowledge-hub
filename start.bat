@echo off
chcp 65001 >nul
echo ========================================
echo  伴生式知识中枢 — Spring Boot 启动脚本
echo ========================================
echo.

REM 检查 Java
java -version >nul 2>&1
if %errorlevel% neq 0 (
    echo [错误] 未找到 Java，请安装 JDK 17+ 并配置 JAVA_HOME
    pause
    exit /b 1
)

REM 检查 Maven
mvn -version >nul 2>&1
if %errorlevel% neq 0 (
    echo [错误] 未找到 Maven，请安装 Maven 3.8+ 并配置 PATH
    pause
    exit /b 1
)

echo [信息] 编译并启动项目...
echo.
call mvn spring-boot:run -Dspring-boot.run.profiles=dev
if %errorlevel% neq 0 (
    echo [错误] 启动失败，请检查配置
    pause
    exit /b 1
)

pause
