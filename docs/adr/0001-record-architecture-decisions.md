# 0001. Record architecture decisions

- Status: accepted
- Date: 2026-12-10

## Context

Recanta is built in phases by a small team. Decisions about stores, protocols and service boundaries need to survive beyond chat threads and commit messages.

## Decision

Keep lightweight ADRs in `docs/adr/`, numbered sequentially, using `0000-template.md`. The system design lives in `docs/architecture.md`; ADRs record deviations from it and choices it leaves open.

## Consequences

A changed decision gets a new ADR that supersedes the old one; old ADRs are never edited beyond their status line.
