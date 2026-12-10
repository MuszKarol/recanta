# 0002. Gradle monorepo with convention plugins

- Status: accepted
- Date: 2026-12-10

## Context

The target system has 24 services sharing security, event schemas and observability. Versions must stay aligned.

## Decision

- One repository, Gradle 9 with the Kotlin DSL and a version catalog in `gradle/libs.versions.toml`.
- Convention plugins in the `build-logic` included build: `recanta.java-conventions` (Java 25 toolchain, Spring Boot and Spring AI BOMs, test setup) and `recanta.spring-service` (Boot application, Actuator, tracing, Jib image).
- Every directory under `services/` with a `build.gradle.kts` is included automatically as a project named after the directory.
- Tests tagged `integration` (Testcontainers) run only with `-Pintegration`.

## Consequences

Adding a service means creating a directory with a three-line build file. The build fails on compiler warnings, which keeps generated and handwritten code clean.
