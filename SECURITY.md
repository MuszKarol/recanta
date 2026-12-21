# Security policy

## Reporting a vulnerability

Please do not open a public issue. Report it privately through **Security > Report a vulnerability** on the GitHub repository, with steps to reproduce and the affected version or commit.

You get an answer within 5 working days. Fixes are released as soon as they are ready and credited in the changelog unless you ask otherwise.

## Supported versions

Only the latest release and `dev` receive security fixes.

## How the project is checked

- Dependencies and images: Trivy on every service SBOM and released image, `npm audit`, `pip-audit` and Dependabot, see [.github/workflows/security.yml](.github/workflows/security.yml).
- Released images are signed with cosign and carry a CycloneDX SBOM attestation.
- Security tests are tagged `extended` and run with `./gradlew extendedTest`.
