# StudyBuddy Backend

StudyBuddy helps students find course-specific study groups and study together.
This repository contains the Java 25 / Spring Boot API, PostgreSQL entities,
repositories, API documentation and backend tests. The web and Android client
lives in [studybuddy-app](https://github.com/438-p03-g4/studybuddy-app).

## Live services

| Service | URL |
| --- | --- |
| Production web client | https://studybuddy-app-6yic.onrender.com/ |
| Production API | https://study-buddy-63f0.onrender.com |
| API health | https://study-buddy-63f0.onrender.com/actuator/health |
| Current session profile | https://study-buddy-63f0.onrender.com/api/auth/me |
| API specification | [openapi.yaml](openapi.yaml) |
| Operations and all six scenario cards | [docs/runbook.md](docs/runbook.md) |

Health should return HTTP 200 with `"status":"UP"`. A cold Render free instance
can take around a minute to wake up. The profile endpoint requires a sign-in;
an anonymous 401 there does not mean that the service is down.

## Local API and PostgreSQL

Requirements: Git, Docker Desktop/Engine running with Docker Compose v2,
Internet access for the first build, and a free local port 8080.

Run these commands in PowerShell from a fresh clone:

```powershell
git clone https://github.com/438-p03-g4/studybudy-backend.git
cd studybudy-backend
git switch main
git rev-parse HEAD
docker --version
docker compose version
docker info
docker compose --env-file .env.example config --quiet
docker compose --env-file .env.example up --build -d
docker compose --env-file .env.example ps
curl.exe --fail --max-time 90 http://localhost:8080/actuator/health
```

The checked-in `.env.example` provides local-only values. Passing it explicitly
avoids creating a secret-bearing `.env` file in the repository. Compose supplies
the JDBC URL and exposes the API at port 8080; its local PostgreSQL data is kept
in a named volume. This path does not need Neon credentials.

The OAuth sample values are fake. They support a startup check, not Google or
GitHub sign-in. A real login needs team-managed development OAuth clients and
matching provider callback URLs. See [authentication setup](docs/runbook.md#authentication-and-configuration).

If startup is not ready, inspect logs instead of repeatedly rebuilding:

```powershell
docker compose --env-file .env.example logs --tail=100 db api
```

On macOS/Linux use `curl` instead of `curl.exe`. Stop without deleting data:

```powershell
docker compose --env-file .env.example down
```

## Tests

Run the backend suite in the build container:

```powershell
docker compose --env-file .env.example --profile test run --build --rm tests
```

Or, with a local JDK 25, run from the backend repository:

```powershell
.\gradlew.bat test
```

On macOS/Linux: `./gradlew test`. Expected result: `BUILD SUCCESSFUL`.
Native HTML reports are written to `build/reports/tests/test/index.html`.
Container test reports are inside the disposable container unless separately
exported. The GitHub workflow is [.github/workflows/ci.yml](.github/workflows/ci.yml).

The suite includes group validation, user identification, OWNER membership,
H2 persistence and signed-JWT security tests. H2 tests do not prove that Neon
or a deployed OAuth flow works. Record the actual commit, test count and CI URL
for each release; do not reuse an old count or invent a coverage percentage.

## Start the client

In a separate terminal:

```powershell
git clone https://github.com/438-p03-g4/studybuddy-app.git
cd studybuddy-app
npm ci
$env:EXPO_PUBLIC_API_URL="http://localhost:8080"
npm run web
```

Open the address printed by Expo, normally http://localhost:8081.
For a local client against the hosted API, set `EXPO_PUBLIC_API_URL` to
`https://study-buddy-63f0.onrender.com` before starting Expo instead.
Restart Expo after changing environment variables. `EXPO_PUBLIC_*` values are
public client configuration, never a place for secrets.

For an Android emulator, the local API address is `http://10.0.2.2:8080`.
The client provides `npm run android` for a native development build. UI startup
does not prove that native OAuth is implemented or that authentication works
against production. Verify the native login flow separately.

Client checks in its own repository:

```powershell
npm run typecheck
npx --no-install expo export --platform web
npx playwright install chromium
npm run test:e2e
```

Inspect the actual Playwright setup before claiming a real API/PostgreSQL e2e
test: the earlier onboarding tests mocked the group API.

## Authentication status

The inspected release still uses Google/GitHub OAuth2 login sessions for most
routes. The group-creation JWT chain added in [PR #24](https://github.com/438-p03-g4/studybudy-backend/pull/24)
is enabled only when `app.security.group-jwt.enabled=true` and a production
`JwtDecoder` is available. In that mode `POST /groups` requires a bearer token;
session cookies alone do not authenticate it. The JWT subject must identify a
local user by numeric ID.

Shared token issuance, decoder configuration, frontend bearer handling and
deployment integration are tracked in [issue #30](https://github.com/438-p03-g4/studybudy-backend/issues/30).
The decoder and signing keys in the tests are not a production authentication
service. See the runbook before changing the flag.

Cross-site session sign-in requires compatible cookie, CORS and browser
settings. A profile that loads directly on Render while the client gets 401
can indicate a filtered third-party session cookie. The runbook describes how
to diagnose this without treating a browser exception as the product fix.

## Tagged releases and the rollback demo

Production releases must map to a published GitHub Release and its exact commit.
The verified backend release pair on December 3, 2026 is:

| Release | Commit |
| --- | --- |
| [v0.3.1](https://github.com/438-p03-g4/studybudy-backend/releases/tag/v0.3.1) | `30324213bfc35bd4c4c0acd1f396807183c343f1` |
| [v0.2.0](https://github.com/438-p03-g4/studybudy-backend/releases/tag/v0.2.0) | `5fd662208217d392d54243d9d34411c697df0125` |

Use [the rollback and forward procedure](docs/runbook.md#scenario-2-rollback-production-then-forward)
to move between them. A previous deployment of the same commit is not an older
code release. Deploying `main` or clicking **Deploy latest commit** is not proof
that a tagged release was selected. A code rollback does not roll back Neon data.

The frontend has its own repository and release history. Its verified
`v0.3.1` commit is `155df383de5ed9419904213980acfdf06df319d8`; do not assume that
a matching tag name means both services are already deployed from those commits.

## Production configuration and operational readiness

Render holds database and OAuth secrets. Set `FRONTEND_ORIGIN` to the real client
origin and `FRONTEND_SUCCESS_URL` to its `/login/success` URL. For the production
URLs listed above, configure:

```text
FRONTEND_ORIGIN=https://studybuddy-app-6yic.onrender.com
FRONTEND_SUCCESS_URL=https://studybuddy-app-6yic.onrender.com/login/success
```

Full configuration, deployment, rollback, secret rotation, logs, database
failure recovery and the six scenario cards are in [docs/runbook.md](docs/runbook.md).
The runbook identifies unimplemented admin-role revocation and request-ID
logging instead of claiming those scenario cards already pass.

The current ignore file does not comprehensively exclude backend build state
and local secret files. Keep `.env`, `local.properties`, `.gradle/` and `build/`
out of commits and address the ignore rules through review. Never use
`git add .` without checking what it stages.

For onboarding blockers, open one issue per problem with the `onboarding` label,
the step, expected/actual result, sanitized output, tested commit and platform.

## Team and project references

- [Merge captain and deputy](https://github.com/438-p03-g4/studybuddy-app/blob/main/docs/captains.md)
- [Team agreement](https://github.com/438-p03-g4/studybuddy-app/blob/main/docs/team_agreement.md)
- [Project 03 guide and scenario cards](https://github.com/CST-438-projects/cst438-docs/blob/main/projects/p3/README.md)

Documentation checked against backend commit
`30324213bfc35bd4c4c0acd1f396807183c343f1` on December 3, 2026.
These instructions have not themselves been executed as a new production
rollback or secret-rotation exercise. Record rehearsal evidence in the runbook.
