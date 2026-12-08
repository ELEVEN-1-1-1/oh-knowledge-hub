@echo off
echo ========================================
echo  伴生式知识中枢 — Vue3 前端启动
echo ========================================
echo.
echo [1/2] 安装依赖...
call npm install
if %errorlevel% neq 0 (
    echo [错误] npm install 失败
    pause
    exit /b 1
)
echo.
echo [2/2] 启动开发服务器...
echo       前端: http://localhost:5173
echo       后端 API 请先启动: mvn spring-boot:run
echo.
call npm run dev
pause
