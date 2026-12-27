# Contributing

## Setup

JDK 25, Docker, Node.js 22 and Python 3.10+. The local stack is described in [deploy/compose/README.md](deploy/compose/README.md).

```bash
./gradlew build                          # services, platform-commons, Java SDK
./gradlew build -Pintegration            # plus Testcontainers tests (Docker)
(cd console && npm ci && npm test && npm run format:check)
(cd sdk/python && pip install -e '.[dev]' && pytest && ruff check .)
```

## Workflow

1. Branch from `dev`: `<type>/<short-description>`, where type is `feature`, `fix`, `refactor`, `chore`, `docs` or `test`.
2. Keep one logical change per commit. Subjects are imperative and capitalized, without a trailing period: `Add retry to the outbox relay`.
3. Open a pull request to `dev`. CI does not run there, so run the commands above first, or start CI on your branch by hand from the Actions tab.
4. `main` only receives release PRs from `dev`, opened by hand. CI and the Security workflow run on them and must be green.

## Release

1. In a PR to `dev`, move the `Unreleased` entries of `CHANGELOG.md` under `## [X.Y.Z] - YYYY-MM-DD` and set `image.tag` in `deploy/environments/prod/common.yaml` to `X.Y.Z`. Check with `scripts/release-notes.sh vX.Y.Z`.
2. Open the release PR from `dev` to `main` and merge it when CI is green.
3. Tag that commit: `git tag vX.Y.Z origin/main && git push origin vX.Y.Z`.
4. Start the Release workflow by hand with that tag. It creates the GitHub release from the changelog.

Nothing is published on its own, and images only when the repository variable `PUBLISH_IMAGES` is `true`. In that case run the Publish images workflow on `main` after step 2: it repeats CI and pushes the images to `ghcr.io/muszkarol/recanta`. The Release workflow then also gives them the version tag and moves the `release` branch, which production follows and syncs by hand.

## Guidelines

- A service follows the hexagonal layout of [ADR 0003](docs/adr/0003-hexagonal-domain-services.md): domain and application code do not depend on adapters.
- New behaviour comes with tests. Tests that need Docker are tagged `integration`; slow, security and many-case tests are tagged `extended` and run with `./gradlew extendedTest`.
- Contracts in `contracts/` change together with their producers and consumers.
- Decisions that are hard to reverse get an ADR in `docs/adr/`, from [the template](docs/adr/0000-template.md).
- Code, comments and docs are in English. Comment only what the code cannot say.
- Never commit secrets: local values go in `.env`, which is ignored; `.env.example` holds placeholders.

Report vulnerabilities privately, as described in [SECURITY.md](SECURITY.md).
