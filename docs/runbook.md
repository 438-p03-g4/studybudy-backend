# StudyBuddy operations and scenario runbook

[Back to README](../README.md)

Updated December 3, 2026. Code baseline:
[`30324213bfc35bd4c4c0acd1f396807183c343f1`](https://github.com/438-p03-g4/studybudy-backend/tree/30324213bfc35bd4c4c0acd1f396807183c343f1).
This document is an operating procedure, not a claim that every scenario has
been performed. Record observed results and unresolved gaps below.

## Service map

| Component | Location |
| --- | --- |
| Web frontend | https://studybuddy-app-6yic.onrender.com/ |
| Backend | https://study-buddy-63f0.onrender.com |
| Health | https://study-buddy-63f0.onrender.com/actuator/health |
| Signed-in profile | https://study-buddy-63f0.onrender.com/api/auth/me |
| Backend dashboard | https://dashboard.render.com/web/srv-dbqku15ckfvc73f8umj0/events |
| Backend repository | https://github.com/438-p03-g4/studybudy-backend |
| Frontend repository | https://github.com/438-p03-g4/studybuddy-app |
| Production database | Team-managed Neon PostgreSQL project; connection details stay private |

Sprint 4 captain: Victor Borba (`Levrau`). Deputy: Braeden Migay (`bmigay`).
Recheck [docs/captains.md](https://github.com/438-p03-g4/studybuddy-app/blob/main/docs/captains.md)
before later sprints. The operator needs access to the actual team Render
workspace and, for database credential work, the correct Neon project/branch.

## Scenario readiness

| Card | Available procedure and current limitation |
| --- | --- |
| Non-owner access | Demonstrate a signed-in non-member receiving 403 for a group's forum, with an owner/member 200 control. Group OWNER-only transfer is separate from forum membership. |
| Roll back and forward | Exact backend release commits and both artifact-reuse and specific-commit paths are documented. Check build retention and DB compatibility first. |
| Health and request log | Health exists. No application request-ID filter or per-request log line was found in the inspected source; correlation is a remaining implementation gap. |
| Revoke admin and show 403 | Not implemented in the inspected source. Group OWNER/MEMBER roles are not a global ADMIN role. |
| Rotate leaked secret | Provider/Neon and Render rotation procedures are documented; execute and record a controlled rehearsal. |
| Database unreachable | Recovery and local fault rehearsal are documented. A production-safe fault mechanism and observed user behavior still need rehearsal. |

## Authentication and configuration

### Current authentication modes

Most routes use OAuth2 browser sessions. Google and GitHub start at:

```text
/oauth2/authorization/google
/oauth2/authorization/github
```

Provider callbacks are on the API, not on the frontend:

```text
https://study-buddy-63f0.onrender.com/login/oauth2/code/google
https://study-buddy-63f0.onrender.com/login/oauth2/code/github
```

After success, Render must redirect to the deployed client's `/login/success`.
For separate local development OAuth clients, use the corresponding
`http://localhost:8080/login/oauth2/code/...` callbacks and set the success URL
to `http://localhost:8081/login/success`.

### Required deployment variables

| Variable | Purpose |
| --- | --- |
| `DATABASE_URL` | JDBC PostgreSQL URL, normally `jdbc:postgresql://HOST/DATABASE?sslmode=require` plus the team's required connection options |
| `DATABASE_USERNAME` | Neon application database role |
| `DATABASE_PASSWORD` | That role's private password |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Google OAuth client settings |
| `GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET` | GitHub OAuth app settings |
| `FRONTEND_ORIGIN` | Exact origin `https://studybuddy-app-6yic.onrender.com`, without a path |
| `FRONTEND_SUCCESS_URL` | `https://studybuddy-app-6yic.onrender.com/login/success` |
| `PORT` | Supplied by Render; the Docker entrypoint listens on it |

Do not paste the values of secrets, session cookies or authorization headers
into issues, screenshots, logs or this runbook. A native `gradlew bootRun`
process needs its environment configured separately; Compose's env file is
not automatically loaded by Spring Boot.

### JWT group-creation mode

`GroupJwtSecurityConfig` applies only to `POST /groups`, only when
`app.security.group-jwt.enabled=true`. Its environment-variable equivalent is
`APP_SECURITY_GROUPJWT_ENABLED=true`. Keep it disabled until all of these are
ready together:

- A production `JwtDecoder` validates the real issuer's signature, issuer,
  audience, expiration and applicable timestamps.
- Token `sub` contains the positive numeric ID of the existing local user.
- The frontend obtains the StudyBuddy token and sends `Authorization: Bearer ...`.
- The real login-to-creation flow has been verified on the target deployment.

The enabled route is stateless and does not use session cookies for identity.
The test-only decoder and generated test keys are not production keys. Other
session-based routes are not migrated by this switch.
Track the remaining integration in [issue #30](https://github.com/438-p03-g4/studybudy-backend/issues/30).
Enabling the flag without a decoder can prevent startup; enabling it before
the frontend sends tokens rejects existing session-only creation requests.

### Session-cookie, CORS and CSRF diagnosis

The inspected application sets `SameSite=None`, `Secure=true` and forwarded
headers support. The frontend's session requests use `credentials: 'include'`.
Browser third-party-cookie rules can still exclude the cookie.

If login reaches `/login/success` but the client reports no active session:

1. In the same browser profile, open the API's `/api/auth/me` directly.
2. If the profile loads there, inspect the frontend Network request to that
   same endpoint: status, CORS response headers, and Cookies > filtered-out
   request cookies. Do not share the cookie value.
3. If a cookie is blocked, record Chrome's exact reason. A site-specific
   localhost third-party-cookie exception was needed in the December 2 local
   test. This is a diagnostic workaround, not proof the product works in an
   untouched browser. Retest the production frontend separately.
4. If the direct API request is also unauthenticated, investigate the OAuth
   callback, session creation and deployment restart instead.

The current CORS configuration allows GET, POST and OPTIONS; PATCH/DELETE
cross-origin calls need a reviewed configuration change. Session-authenticated
mutations also require correct CSRF integration. A preflight failure or CSRF
403 is not proof of an ownership or admin permission check. Do not disable
CSRF globally to make a scenario appear to pass.

## Local startup and test rehearsal

From the backend repository, use the checked-in local-only env example:

```powershell
docker compose --env-file .env.example config --quiet
docker compose --env-file .env.example up --build -d
docker compose --env-file .env.example ps
docker compose --env-file .env.example logs --tail=100 db api
curl.exe --fail --max-time 90 http://localhost:8080/actuator/health
docker compose --env-file .env.example --profile test run --build --rm tests
```

Expected: local PostgreSQL healthy, API running, health HTTP 200/UP, and test
command `BUILD SUCCESSFUL`. OAuth placeholders cannot sign in a real user.
This document update did not rerun Docker; record actual startup/test evidence.

With a native JDK 25, `.\gradlew.bat test` runs the backend suite and creates
`build/reports/tests/test/index.html`. Use `./gradlew test` on macOS/Linux.
The H2 tests do not exercise the deployed Neon connection or a complete provider
OAuth flow. The [CI workflow](../.github/workflows/ci.yml) runs Gradle tests.

Stop the stack with `docker compose --env-file .env.example down`. This retains
the database volume. No volume deletion is required by these scenarios.

## Release inventory and production deployment

### Verified releases

| Component | Release | Full commit SHA |
| --- | --- | --- |
| Backend | [v0.3.1](https://github.com/438-p03-g4/studybudy-backend/releases/tag/v0.3.1) | `30324213bfc35bd4c4c0acd1f396807183c343f1` |
| Backend previous release | [v0.2.0](https://github.com/438-p03-g4/studybudy-backend/releases/tag/v0.2.0) | `5fd662208217d392d54243d9d34411c697df0125` |
| Frontend | [v0.3.1](https://github.com/438-p03-g4/studybuddy-app/releases/tag/v0.3.1) | `155df383de5ed9419904213980acfdf06df319d8` |

The supplied Render Events export showed backend `3032421` Live on December 3.
Recheck the dashboard before operating: this is a snapshot, not a live status
page. Only one frontend release tag was present at inspection. No previous
tagged frontend release is assumed. Backend and frontend `main` can differ
from the published releases.

Verify tags in each appropriate local repository:

```powershell
git fetch origin --tags
git rev-parse 'v0.3.1^{commit}'
```

For the backend's older target:

```powershell
git rev-parse 'v0.2.0^{commit}'
```

### Deploy a tagged backend commit

1. Match the GitHub Release tag to its full commit SHA and passing CI.
2. In Render select the **Study Buddy backend Web Service**, then Events/Deploys.
3. Use **Manual Deploy > Deploy a specific commit**, paste the release SHA,
   and select **Deploy Commit**.
4. Wait for **Live** and confirm the displayed SHA matches the selected release.
5. Run the health check and an agreed feature smoke test. Record deployment ID,
   release, SHA, operator, timestamp and results.

The Docker build supplies Java 25, builds `app.jar` and binds to Render's `PORT`.
Builds can fail while the last successful deployment continues serving; verify
the live SHA rather than assuming the attempted deploy became production.
Dashboard deployment of a specific commit disables automatic deploys. Keep
auto-deploys off for a manual tag-only release process; CI passing on arbitrary
`main` is not a substitute for a release tag. [Render deployment reference](https://render.com/docs/deploys).

### Frontend deployment and smoke test

Select the frontend Static Site, its own release SHA and the build-time
`EXPO_PUBLIC_API_URL=https://study-buddy-63f0.onrender.com`. Do not build with
localhost as the production API or include secrets in public variables.

The inspected frontend uses Expo `web.output: static`. Build with
`npm ci` followed by `npx expo export --platform web`, and publish `dist`.
Check exported routes and Render routing rather than blindly adding an SPA
catch-all that bypasses the static route files. Open `/login/success` directly
as a routing smoke test. Then sign in with a demo account, check `/api/auth/me`,
and exercise the feature being demonstrated.

Use a disposable demo group with a recognizable name. Confirm group creation,
OWNER membership, and My Groups visibility if those are the claimed features.
Search in the inspected controller filters out groups the signed-in user has
already joined, so absence from Find Groups alone does not mean creation failed.

## Scenario 1: a user does not own a resource

Use two separate browser profiles with separate demo users; two tabs in one
profile normally share a session. First confirm each identity through
`/api/auth/me`. Use a disposable group owned by A and record its numeric ID.

### Membership-restricted read, supported by the current controller

1. As A, open `/groups/GROUP_ID/forum` on the API. Expect 200 for an existing
   group that A belongs to.
2. As B, who is not a member, request the exact same URL. Expect **403**, not
   another group's data. Capture the status in Network, not only an error label.
3. Confirm the request is authenticated as B. A login redirect/401 demonstrates
   missing authentication, not a non-owner authorization decision.

This resource uses membership-based access: a non-owner who is a legitimate
member is allowed to read the forum. Explain that policy explicitly.

### OWNER-only mutation, when the client request prerequisites work

`PATCH /groups/GROUP_ID/owner` accepts `{"newOwnerId": MEMBER_USER_ID}`.
The requester must be the group's OWNER and the target user must already be
a member. A signed-in ordinary member attempting this operation should receive
403 from the controller and leave ownership unchanged.

First establish an owner-success control using the same request path with valid
CSRF handling and working CORS. Otherwise a CSRF/preflight rejection could look
like the expected denial without testing ownership. Use a disposable group and
return ownership to the demo owner after testing. The current CORS method list
is a known blocker for cross-origin PATCH; do not claim this mutation demo has
been verified until that is addressed.

## Scenario 2: rollback production then forward

### Preflight and scope

This procedure demonstrates the **backend** release pair above. Tell the
instructor which service changes; the frontend has an independent history.
If both services must move, first identify a tested, compatible tagged pair
for both repositories. Do not label an arbitrary frontend commit a past release.

Before starting, record the live tag/SHA, deployment ID, current health, frontend
URL, relevant configuration names, and the precise forward target. Check schema
compatibility: Hibernate currently uses `ddl-auto: update`; a code deploy does
not undo schema/data changes and an older binary can be incompatible with the
current database. Do not proceed with an incompatible target. Keep a tested
recovery deployment ready and use demo data for smoke tests.

For the inspected release pair, the intended sequence is:

```text
v0.3.1 / 30324213bfc35bd4c4c0acd1f396807183c343f1
    -> v0.2.0 / 5fd662208217d392d54243d9d34411c697df0125
    -> v0.3.1 / 30324213bfc35bd4c4c0acd1f396807183c343f1
```

### A. Reuse a previous successful deployment, if retained

1. Open backend Events/Deploys and find a successful deploy of the **older
   release SHA**, not another deployment of the current SHA.
2. Select **Rollback**, verify the target, then **Rollback to this deploy**.
3. Wait for Live and check the live commit and health.

The Events export contained several deployments of `3032421`. Moving between
those does not demonstrate rollback to `v0.2.0`. The export did not show a
deployment of `5fd6622`; do not assume its artifact is retained.

### B. Rebuild the previous tagged commit if no artifact is available

Use **Manual Deploy > Deploy a specific commit** with the complete `v0.2.0`
SHA above. Wait for Live. This is a code-version rollback by rebuilding the old
release, not reuse of an old artifact. It uses the service's current build and
environment configuration; confirm those are compatible with the old code.

### Verify the old release

Show the changed live SHA and issue this read-only check:

```powershell
curl.exe -sS -i --max-time 90 https://study-buddy-63f0.onrender.com/actuator/health
```

Expected: HTTP 200 and `"status":"UP"`. Then exercise one capability that the
older release actually supported, such as course search using the `course`
parameter and its required authentication. Newer UI features can be unavailable
against the older API; report the actual behavior.

### Forward to the original release

Deploy the **recorded original release SHA** using Manual Deploy > Deploy a
specific commit, or restore its retained successful artifact where available.
Do not use Deploy latest commit unless it has first been verified to be that
exact tagged SHA. Wait for Live, repeat health and the original feature smoke
test, and record the restored version. Leave the release-selection policy
explicit; do not automatically reenable deploy-on-every-commit.

### Configuration and database facts

Render artifact rollback can reuse historical deployment environment values;
current environment-group values and some service settings behave differently.
Do not assume code-only behavior or that a historical credential is safe to
reuse. A fresh specific-commit deploy uses current service configuration.
After secret rotation, do not restore a leaked historical credential. Neon data
is external and is not restored by either code deployment path.
[Render rollback details](https://render.com/docs/rollbacks).

Suggested narration: "We have changed production from the current tagged
release to the previous tagged release. The commit and health check verify the
rollback. Now we are restoring the recorded original release. Database data is
not being rolled back."

## Scenario 3: health endpoint and the matching request log

Generate a harmless identifiable request; preserve its UTC timestamp:

```powershell
$scenarioRequestId = "demo-" + [guid]::NewGuid().ToString("N")
[DateTime]::UtcNow.ToString("o")
curl.exe -sS -i --max-time 90 -H "X-Request-ID: $scenarioRequestId" https://study-buddy-63f0.onrender.com/actuator/health
$scenarioRequestId
```

Open the backend service's **Logs**, filter the timestamp range and, if request
logging is implemented, search for that request ID. Show the line containing
the method, path, status and correlation ID. Local logs are available through
`docker compose --env-file .env.example logs --tail=100 api`.

**Current gap:** no server request-ID generator/filter or one-line-per-request
logger was found in the inspected source. Sending the header alone does not
create such a log. A Spring startup message or Hibernate query is not the
required matching request line. Render's built-in HTTP request logs require
a Pro workspace or higher, so do not rely on them on the shown Free service.

Before claiming this card passes, implement and test request-ID propagation
and a sanitized completion log (method, path, status, duration, ID) to stdout;
return the ID in the response and omit credentials/body/query secrets. Then
repeat this request on the released deployment and capture the actual line.
[Render logging reference](https://render.com/docs/logging).

## Scenario 4: revoke ADMIN and demonstrate 403

**Current gap:** the inspected `User` entity has no global ADMIN role and no
admin-only controller/role-revocation path was found. `Membership.role` is
group-scoped (`OWNER` or `MEMBER`); transferring group ownership is not revoking
a user's application-admin role. An unrelated 403 does not satisfy this card.

Before rehearsal, implement and document the real database role field/table,
admin-only endpoint and authorized revocation mechanism. Add an integration
test that proves access changes from success to 403 after revocation. Specify
how existing sessions/tokens observe revocation; issuing a new token alone
must not hide a still-valid old admin token.

The completed live procedure must identify a dedicated demo admin, show an
allowed request, revoke only that user's admin grant using the implemented
mechanism, and repeat the same protected request to show 403. Restore only
the intended demo grant afterward. Do not run invented SQL against a nonexistent
role column or change the Render operator's permissions as a substitute.

## Scenario 5: a secret leaked; rotate it

Identify which credential leaked, where it is used and which person owns its
provider settings. Treat the value as compromised; removing a message or Git
commit does not revoke it. Keep the exercise on designated demo credentials
when no actual leak exists. Record credential names and actions, not values.

### Google or GitHub client secret

1. Open the correct Google Cloud OAuth client or GitHub OAuth App configuration
   in the provider's account. Match the client ID and callback URLs.
2. Generate/reset the replacement client secret using the provider's supported
   operation. Check whether that operation immediately invalidates the old one
   or supports a short overlap; plan the update accordingly.
3. Update only the matching Render secret (`GOOGLE_CLIENT_SECRET` or
   `GITHUB_CLIENT_SECRET`) and any other legitimate consumers. Save and deploy
   the intended tagged code with the new configuration.
4. Revoke the old secret if it remains valid. Remove exposed copies and review
   affected logs/history without republishing the credential.
5. Check API health and perform a fresh login through the affected provider.
   An already logged-in session is not proof the new client secret works.
   Check the other provider as a regression test.

### Neon application-role password

1. Identify the exact Neon project, branch, database and application role. Note
   all consumers and prepare their configuration updates before the reset.
2. In Neon select the branch, **Roles**, the application role, and **Reset
   password**. The reset is immediate for new connections.
3. Update Render `DATABASE_PASSWORD`; update any URL that embeds the old password
   and other legitimate consumers. Keep usernames/hosts consistent. Save and
   redeploy the intended release so connection pools establish fresh sessions.
4. Verify health and one database-backed read/write with disposable demo data.
   Review active sessions if immediate session termination is required; a
   password change is not proof every existing database session was disconnected.

Do not put the password in a shell command or SQL statement shown on screen.
The Neon Console reset avoids leaving a plaintext password in SQL history.
[Neon password reset reference](https://neon.com/docs/manage/roles#reset-a-password).

If recovery is necessary, correct the replacement credential or issue another
replacement. Do not restore the leaked credential through an old deployment's
environment snapshot. Record the new deployment ID and successful fresh checks.

### JWT key, if production JWT issuance is implemented

Locate the actual signing-key/verification-key configuration first. None is
defined as a complete production setup in this snapshot. Follow its documented
key-ID, token-lifetime and revocation strategy; update the issuer and verifier
together and prove that compromised-key tokens are rejected. Do not rotate the
test key class or invent a `JWT_SECRET` environment variable as a substitute.

## Scenario 6: database unreachable

### Diagnose and recover a real incident

1. Record the user-visible failure, UTC time, deployment SHA and health response.
   Inspect Render logs for datasource/Hikari, authentication, DNS, TLS and
   connectivity errors. Sanitize connection details before sharing.
2. Check Neon project/branch/compute status and provider status. Confirm the
   configured host, database, application role and TLS options privately.
3. Compare the start time with recent deploys, environment edits and rotations.
   Repair the specific connection/configuration issue. Avoid repeated deploys
   or treating a database outage as a reason to delete/recreate data.
4. After connectivity is restored, wait for pool recovery; restart/redeploy the
   intended release if the pool does not recover. Confirm the live SHA.
5. Repeat health and a real authenticated database-backed request. Check for
   duplicate writes before retrying a previously interrupted creation request.

With the normal datasource health indicator, a reachable process with an
unreachable DB should report health DOWN/503 after its connection timeout.
A failed application startup or unreachable process can instead produce a
platform error/timeout. Verify the observed behavior; do not promise one status
for every failure. Current generic persistence failures are not guaranteed to
produce a sanitized application-wide 503 response.

### Controlled local rehearsal

Use only the disposable local Compose database. Confirm the local stack is
healthy, then:

```powershell
docker compose --env-file .env.example stop db
curl.exe -sS -i --max-time 90 http://localhost:8080/actuator/health
docker compose --env-file .env.example logs --tail=100 api
```

Exercise a client read against this **local** API and record what the user sees.
Recover with:

```powershell
docker compose --env-file .env.example start db
docker compose --env-file .env.example ps
curl.exe -sS -i --max-time 90 http://localhost:8080/actuator/health
```

Allow the DB health check to become healthy and verify application recovery.
No volumes or data need to be deleted. This local rehearsal is not evidence
that a production scenario was performed.

### Production-card limitation

Before performing this live card, the captain must prepare a reversible,
rehearsed connectivity-fault mechanism for the actual demo database setup and
a recovery step. Do not disable a shared Neon service on the assumption that
its console has a particular stop/pause action; serverless compute can wake on
new requests. Do not reset production credentials merely to manufacture a fault.

Changing `DATABASE_URL` and redeploying is not reliable proof of a live outage:
the new instance may fail to start while Render keeps the previous healthy
deployment serving traffic. Verify that requests actually encounter the fault.
Until a suitable live mechanism and observed recovery are recorded, mark the
production fault-injection demonstration as unrehearsed rather than complete.

## Troubleshooting quick reference

| Symptom | Action |
| --- | --- |
| Render is slow after idle | Allow the cold start, inspect logs, then retry health once ready. |
| Frontend cannot fetch API | Check build-time API URL, API health, exact frontend origin and Network errors. |
| Profile works directly, client gets 401 | Inspect filtered-out session cookies and browser third-party-cookie policy. |
| All session mutations return 403 | Inspect CSRF handling; do not mistake it for permission enforcement. |
| PATCH/DELETE blocked before server handler | Inspect OPTIONS/CORS allowed methods and allowed origin. |
| JWT-enabled creation returns 401 | Check issuer, audience, key, timestamps, local numeric subject and frontend Authorization header. |
| App will not start after JWT switch | Verify a real JwtDecoder bean and its dependencies/configuration exist; restore the recorded prior mode if rollout was premature. |
| Docker command unavailable | Install/start Docker Desktop through the team's normal setup; `docker info` must succeed. |
| Local DB password mismatch | Existing volumes retain their original password. Correct configuration; do not delete a volume to hide it. |
| Rollback button points to same SHA | It is another deployment of the same code. Select the older release SHA. |
| Previous artifact unavailable | Rebuild the verified older tagged SHA using Deploy a specific commit. |
| Deploy failed but app appears healthy | Check the live SHA; the previous deployment may still be serving. |
| Request ID cannot be found | Verify request logging is actually implemented; sending a header does not create a log line. |

## Rehearsal and incident record

Copy one record per attempt into the team's operations/demo notes. Keep private
configuration values out of the record.

| Field | Record actual evidence |
| --- | --- |
| Date/time and operator | UTC timestamp; captain/deputy or responsible teammate |
| Scenario and scope | Backend, frontend, or both; production or local |
| Before | Tag, full SHA, deployment ID and baseline health |
| Target/action | Exact release/configuration name; no secret values |
| Result | Status, visible behavior, matching log evidence where available |
| Recovery/forward | Restored tag/SHA/deployment ID and verification |
| Gaps | Issue link, owner and next step |

No new rollback, secret rotation, production outage, admin revocation or
request-ID logging demonstration was executed while writing these files.
The December 3 Events snapshot establishes the observed backend SHA only.

## References

- [Project 03 requirements and scenario cards](https://github.com/CST-438-projects/cst438-docs/blob/main/projects/p3/README.md)
- [Render manual and specific-commit deployments](https://render.com/docs/deploys)
- [Render rollback behavior and configuration](https://render.com/docs/rollbacks)
- [Render logs and plan limits](https://render.com/docs/logging)
- [Neon application-role password reset](https://neon.com/docs/manage/roles#reset-a-password)
- [Chrome third-party-cookie controls](https://support.google.com/chrome/answer/95647)
- [Spring Boot environment-variable binding](https://docs.spring.io/spring-boot/reference/features/external-config.html)
