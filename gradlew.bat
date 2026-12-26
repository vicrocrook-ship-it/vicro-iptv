@rem Gradle Wrapper launcher (Gradle 8.7) for Windows.
@rem Invokes org.gradle.wrapper.GradleWrapperMain from gradle\wrapper\gradle-wrapper.jar
@rem (official 8.7 wrapper JAR, SHA-256 cb0da6751c2b753a16ac168bb354870ebb1e162e9083f116729cec9c781156b8).
@echo off
setlocal
set APP_HOME=%~dp0
if defined JAVA_HOME (
  set JAVACMD=%JAVA_HOME%\bin\java.exe
) else (
  set JAVACMD=java.exe
)
"%JAVACMD%" %GRADLE_OPTS% %JAVA_OPTS% -classpath "%APP_HOME%gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain %*
exit /b %ERRORLEVEL%
