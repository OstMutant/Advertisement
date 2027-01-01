@echo off
REM ---------------------------------------------------------------------------
REM Description: Runs the application with Maven on this machine, without a Docker image.
REM   Runs the application locally via Maven, no Docker image rebuild -- dev profile
REM   (Vaadin dev mode) by default, or a production Vaadin build + prod profile with --prod.
REM   Requires DB and SeaweedFS already running separately.
REM Usage: scripts\run-local.bat [--prod] [custom-JAVA_HOME-path]
REM   --prod           production Vaadin build (mvnw clean package -DskipTests), prod Spring
REM                     profile, port 8080 with hardcoded local DB/SeaweedFS credentials
REM   (no --prod)      dev profile, Vaadin dev mode, port 8080
REM   <path>           override JAVA_HOME (default D:\Program Files\Java\jdk-25) for either mode
REM Uses: cmd.exe, mvnw.cmd, java.
REM Env: sets JAVA_HOME/PATH for the build itself; with --prod, also sets
REM   SPRING_PROFILES_ACTIVE/APP_PUBLIC_URL/ADMIN_EMAIL/ADMIN_PASSWORD_HASH/AUTH_ISSUER/AUTH_SIGNING_KEY/AUTH_SIGNING_KEY_ID/AUTH_SITE_CLIENT_SECRET/DB_*/S3_* for the running app -- fixed in this script, only PATH is extended from the caller's shell.
REM Input: repo source; marketplace-app\target\marketplace-app-*.jar (built by this same script
REM   before running it).
REM Outputs: running application on port 8080.
REM Returns: 0 on success; non-zero if the Maven build fails.
REM ---------------------------------------------------------------------------

set ROOT=%~dp0..
set PROD=0
set CUSTOM_JAVA_HOME=

for %%a in (%*) do (
  if "%%a"=="--prod" set PROD=1
  if not "%%a"=="--prod" set CUSTOM_JAVA_HOME=%%a
)

if not "%CUSTOM_JAVA_HOME%"=="" (
  set JAVA_HOME=%CUSTOM_JAVA_HOME%
) else (
  set JAVA_HOME=D:\Program Files\Java\jdk-25
)
set PATH=%JAVA_HOME%\bin;%PATH%

if "%PROD%"=="1" (
  echo === Building (production profile) ===
  call "%ROOT%\mvnw.cmd" clean package -DskipTests
  if errorlevel 1 exit /b 1

  echo.
  echo === Starting application (prod profile, port 8080) ===
  set SPRING_PROFILES_ACTIVE=prod
  set DB_HOST=localhost
  set DB_PORT=5432
  set DB_NAME=experiments
  set DB_USER=experiments_user
  set DB_PASSWORD=experiments_user_password
  set S3_ENDPOINT=http://localhost:9000
  set S3_BUCKET=advertisement
  set S3_ACCESS_KEY=admin
  set S3_SECRET_KEY=admin12345
  set S3_REGION=us-east-1
  set S3_PUBLIC_URL=http://localhost:9000/advertisement
  set APP_PUBLIC_URL=http://localhost:8080
  set ADMIN_EMAIL=admin.en@example.com
  set ADMIN_PASSWORD_HASH=$2b$10$2JpoU3mnss4UdSvUsOPjeeJsN3cTnhmg17FDYy0zri3wb0qMp817C
  set AUTH_ISSUER=http://localhost:8080
  set AUTH_SIGNING_KEY=MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSjAgEAAoIBAQDee/ecqeUCnhcT913nIqY9cF3FmY+wG35ncr57DJkWSSf/F0kUpqIHP7PR724Dt51NGEwZLcovIRM5aICgZ0AyC0avm31JbgEuWaSGRyRuB/pQ5ddVJWUbSWItLebJk2MLSQ2YF2bJ9oJ/sq7c7Rp6aGHL69Y3XR0cnpGlCqpaAm2Pa+nBHX3mkH7pTqLKdi6kXHdj3HewKKedUF7q1OuEEzjbonpLms8LVb0pfcLpOFwIjJ7CF0JtT3Bt9bRuTRAZLPVAja4N5e6CuC0vQMjl2kJbvWEix0DwgIr+BtOIcRJLXlFM5kV/U+et/oVEDzR9ENyaDKLFTtqxhpJWXPfjAgMBAAECggEAZR7dJSSHBRCLlrSYxoQWINiglj48c6ObaTNa5hyMu/dWKXgQ7ETsYfUPKvzy+NeMtEy10b/hJFiZHz+jLsSfBd/gKdK3OBe6i7GMuMc/BI+1su00WOvdL3DEIZq6SaYmnyt99UG1o1faamXxWlKd9ULaKFAxlgpJQAfGVMgrMysMYYAqJgNRqBNzRhLqBBvPHe76bkqk/yrqZYuBY0vKj3//MRM8Fg0lEQolCtWEl/EFD8o/0n8/31idYqo0pKmnj1TFmdoNVz2oYDs7jBpYtO6mZuhidQehmdqiIS4nFbkuPuqRg7x0xtdQoaOpNw4q+9WXusZjT8kO3QG2ep3vCQKBgQDxfV/63RhXNIyKkznUsYl+ylvRls+brCL9FkbGk3xqipXwuFuKSqYLShepdKk9uaBVpFFa+8lOugdPmIx7/LVEDBfSx1qxK+YgVUjG2GkeuHp36ei9STccqUp+HyF/u54d9HaDbjE2VDEErKZ+Gx60NCPySd6UjhKCU76AUonVRQKBgQDr2j9Ulg6Fl0BwQPRphHeapsm3z/ryQm9hYrXB+4fcJBY4kHBcZKyl/+bwKQnGmiiXLqbRXDTjPKzs1dyHPOX+xDmyFGhXBJMHqoMbx8O6PNl75WRi1Hun7Bvl1jRZowBrOW2u7XswZnrAWDi+6xC/LaaOm7knhk8nE8DfaspHBwKBgQCq8NvbIVyUhk8h3LuoEpBInwfF4eJNyNjvnDA3ark8VaNzxZyO1O6auTTsr/cJCXg0h19Lb0X9o3N/ZXW0YpsRcxn+Cz3ogjGhG52rnA81PtL6RSqJquUHNdLUWkcFOxLfE2g8+uh9E7WrIGeuhpYCa5IydRXIxJTXil4kScjlnQKBgCgtOXSTS03+gf+dUQVYh3dUyjABweHa51ZTllrBGlep3g8sq7dRfweYHCL1GrE2OYvnaotnharf/yUpGTQAb72Cd8GaMFwCb3ly1nq5AOKM0w+D+CHNyHLGicoRP0G1vrCFS+XslnucOXTikmgTavrmL+VDKbtN6dXiS4zDiEmpAoGAXkteemmv+5cwncUrW/wruW6Arl5rxgfdR2hG4MkgRlSGGsLs1QKMtCslBeHobNO0HUK9L7ktHMsR71lBur4p8hkniPItAAqgVluhYTHEXrHHbaTieCYoo3V0Tv5aW8Hbr3ySMRCe2Sy0SJgtR99vOXMz6XnGLl0btzfpu/eK1DY=
  set AUTH_SIGNING_KEY_ID=dev-signing-key-1
  set AUTH_SITE_CLIENT_SECRET=dev-site-client-secret
  for %%f in ("%ROOT%\marketplace-app\target\marketplace-app-*.jar") do (
    java -jar "%%f"
  )
) else (
  echo === Building (dev profile) ===
  call "%ROOT%\mvnw.cmd" clean package -DskipTests
  if errorlevel 1 exit /b 1

  echo.
  echo === Starting application (dev profile, port 8080) ===
  for %%f in ("%ROOT%\marketplace-app\target\marketplace-app-*.jar") do (
    java -jar "%%f"
  )
)
