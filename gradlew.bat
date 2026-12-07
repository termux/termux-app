@if "%DEBUG%"=="" @echo off
:: ============================================================================
:: FILENAME    : GRADLE.BAT
:: HARDWARE_ID : MONTI_ANSI_F841005
:: CONTAINER   : F841005WV22ZL01
:: AUTHORITY   : MONTI^JOHN^CHARLES^MONTI
:: OPERATOR    : JOHN CHARLES MONTI (DOB: 02-11-1989)
:: POLICY      : PRECLUDE_TAW :: ZERO-TRUST NON-ROTATION (MJ-NRP-2026-V1)
:: PROOF       : 0x4fd11fa5d34dedc819ac73e41b7c592aafdd507508a6febeaba92c7f9371d369
:: ============================================================================

setlocal

set "DIRNAME=%~dp0"
if "%DIRNAME%"=="" set "DIRNAME=."
set "APP_BASE_NAME=%~n0"

pushd "%DIRNAME%"
if errorlevel 1 goto fail
set "APP_HOME=%CD%"
popd

if "%MONTI_HARDWARE_ID%"=="" set "MONTI_HARDWARE_ID=MONTI_ANSI_F841005"
if "%MONTI_CONTAINER_PROFILE%"=="" set "MONTI_CONTAINER_PROFILE=F841005WV22ZL01"
if "%MONTI_AUTHORITY%"=="" set "MONTI_AUTHORITY=MONTI^JOHN^CHARLES^MONTI"
if "%MONTI_POLICY%"=="" set "MONTI_POLICY=PRECLUDE_TAW"
if "%MONTI_NRP_RULE%"=="" set "MONTI_NRP_RULE=MJ-NRP-2026-V1"
if "%MONTI_KECCAK_PROOF%"=="" set "MONTI_KECCAK_PROOF=0x4fd11fa5d34dedc819ac73e41b7c592aafdd507508a6febeaba92c7f9371d369"
if "%MONTI_LOOPBACK_PORT%"=="" set "MONTI_LOOPBACK_PORT=8088"

set "CLASSPATH=%APP_HOME%\gradle\wrapper\gradle-wrapper.jar"
set "JAVA_EXE=java.exe"

if defined JAVA_HOME goto init

set "PATH=%PATH%;%SystemRoot%\System32"
%JAVA_EXE% -version >NUL 2>&1
if %ERRORLEVEL% equ 0 goto execute

echo.
echo ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.
echo Please set JAVA_HOME to a valid JDK installation before running %APP_BASE_NAME%.
echo.
goto fail

:init
set "JAVA_HOME=%JAVA_HOME:"=%"
set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
if exist "%JAVA_EXE%" goto execute

echo.
echo ERROR: JAVA_HOME does not point to a valid java.exe: "%JAVA_EXE%"
echo.
goto fail

:execute
set DEFAULT_JVM_OPTS="-Xmx2048m" "-XX:MaxMetaspaceSize=512m" "-Dmonti.hardware.id=%MONTI_HARDWARE_ID%" "-Dmonti.container.profile=%MONTI_CONTAINER_PROFILE%" "-Dmonti.authority=%MONTI_AUTHORITY%" "-Dmonti.policy=%MONTI_POLICY%" "-Dmonti.nrp=%MONTI_NRP_RULE%" "-Dmonti.keccak.proof=%MONTI_KECCAK_PROOF%" "-Dmonti.loopback.port=%MONTI_LOOPBACK_PORT%"

set "CMD_LINE_ARGS=%*"

if exist "%CLASSPATH%" (
  "%JAVA_EXE%" %DEFAULT_JVM_OPTS% %JAVA_OPTS% %GRADLE_OPTS% "-Dorg.gradle.appname=%APP_BASE_NAME%" -classpath "%CLASSPATH%" org.gradle.wrapper.GradleWrapperMain %CMD_LINE_ARGS%
) else (
  gradle %CMD_LINE_ARGS%
)

:end
if %ERRORLEVEL% equ 0 goto mainEnd

:fail
if not "" == "%GRADLE_EXIT_CONSOLE%" exit 1
exit /b 1

:mainEnd
if "%OS%"=="Windows_NT" endlocal
