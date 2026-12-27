# Security policy

## Reporting a vulnerability

Please do not open a public issue. Report it privately through **Security > Report a vulnerability** on the GitHub repository, with steps to reproduce and the affected version or commit.

## How the project is checked

- Dependencies and images: Trivy on every service SBOM and image, `npm audit`, `pip-audit` and Dependabot, see [.github/workflows/security.yml](.github/workflows/security.yml).
- Published images are signed with cosign and carry a CycloneDX SBOM attestation.
- Security tests are tagged `extended` and run with `./gradlew extendedTest`.
