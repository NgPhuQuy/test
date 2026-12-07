---
name: spring-microservice-build
description: >-
  Build, unit-test, and Checkstyle-lint any Spring Boot 4.1.2 microservice under services/.
  Use when implementing or modifying any Java service in this repository.
---

# Spring Microservice Build & Verification

## Reference Template
Use `services/audit-service/` as the canonical reference for `pom.xml`, `application.properties`, `test/application.properties`, `ApiErrorResponse`, `GlobalExceptionHandler`, `JwtVerifier`, `CorrelationIdFilter`, `JwtAndServiceAuthFilter`, and `SecurityConfig`.

## Steps
1. Set local JDK 26 in PowerShell (required because system PATH defaults to Java 8):
   ```powershell
   $env:JAVA_HOME = "C:\Users\ASUS\.jdks\openjdk-26.0.2"
   $env:Path = "$env:JAVA_HOME\bin;$env:Path"
   ```
2. Run build + unit tests from `services/<service-name>`:
   ```powershell
   .\mvnw.cmd -B verify
   ```
3. Run the strict Checkstyle CI check (includes `src/test`; quote `-D` args in PowerShell 5.1):
   ```powershell
   .\mvnw.cmd -B org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check `
     "-Dcheckstyle.config.location=D:\test\config\checkstyle\checkstyle.xml" `
     "-Dcheckstyle.includeTestSourceDirectory=true" `
     "-Dcheckstyle.consoleOutput=true" `
     "-Dcheckstyle.failOnViolation=true"
   ```
4. Both commands MUST exit with code `0` before marking the service complete.
