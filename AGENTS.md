# Repository Guidelines

Guidance for AI coding agents (Copilot, Cursor, Aider, Claude, etc.) working in Stream’s Android Chat repo. Humans are welcome too; tone is optimised for tools.

### Repository purpose
This project delivers **Stream Chat Android**, a modular SDK spanning low-level client APIs, offline persistence, and both Compose and XML UI kits. Treat it as customer-facing product code: changes ripple to thousands of apps, so prioritise stability, binary compatibility, and polished UX.

### Public repository
This repository is public. Every commit, and every pull request, even a closed one, can be read by anyone, and removing content once it was pushed needs GitHub Support. Never add details of Stream's private backend or internal tooling, in code, docs, scripts, agent instructions or skills:
- database names, schemas, tables and columns;
- service names, ports, topology and internal hostnames;
- names, paths and layout of private repositories, and their binaries and flags;
- internal environment variables, feature flags, test profiles and credentials;
- logs, configs or command output from those systems.

The public API, as the SDK uses it, is fine. Tooling and agent skills that need backend internals, such as running the backend locally, belong in a private repository. If a change needs such details, stop and ask instead of committing them. The few references that already exist, such as the backend checkout the OpenAPI generator uses, stay as they are: don't add detail to them.

### Tech & toolchain
- Language: Kotlin (JVM target 11 across modules) with limited Java interop
- Android min/target: 21 / 34 (verify in `gradle/libs.versions.toml` before raising)
- UI stacks: Jetpack Compose, classic Views, baseline profiles for performance
- Networking & storage: OkHttp, Retrofit + Moshi, Room, Coil, WorkManager
- Build: Gradle Kotlin DSL + `buildSrc/` conventions, version catalogs in `gradle/`
- Static analysis: Spotless (ktlint, XML headers), Detekt, API validator, Jacoco + Sonar
- Testing: JUnit4/5, Mockito-Kotlin, Turbine, Robolectric, Espresso, Paparazzi, Shot

## Project structure
- `stream-chat-android-client/` – core API client, REST/WebSocket, plugin hooks
- `stream-chat-android-ui-common/` – theming, assets, shared UI helpers
- `stream-chat-android-compose/` & `stream-chat-android-ui-components/` – Compose and XML UI kits
- `*-sample/`, `stream-chat-android-ui-uitests/`, `stream-chat-android-test/` – samples, integration, and shared test harnesses
- `buildSrc/`, `config/`, `scripts/`, `fastlane/`, `metrics/` – build logic, lint configs, automation, release metrics, CI helpers

> Modules are published; avoid leaking internal types across boundaries without coordinating version policy.

## Build, test, and validation
- Format/licence: `./gradlew spotlessApply` (auto-fix locally; CI runs `spotlessCheck`)
- Static analysis: `./gradlew detekt` or module-scoped `:module:detekt`
- API dump: `./gradlew apiDump` — regenerate public API dumps for any touched modules. Never manually edit `*.api` files.
- Unit tests: `./gradlew testDebugUnitTest` (or `:module:test` for non-Android modules)
- UI snapshots: `./gradlew verifyPaparazziDebug` (Compose) / `./gradlew shotVerify` (Views)
- Instrumented suites: `./gradlew connectedAndroidTest` or targeted `:stream-chat-android-ui-uitests:connectedCheck`
- Full gate: `./gradlew check`

Prefer module-scoped tasks while iterating; PRs should pass `spotlessCheck`, `detekt`, `apiCheck`, and relevant unit/UI suites before review.

## Coding principles
- **API stability**: Public APIs are validated; favour additive changes and mark deprecations with clear migration paths.
- **Offline-first**: Respect sync contracts in offline/state modules—guard race conditions, idempotency, and background workers.
- **UI parity**: Keep Compose and XML kits behaviourally aligned; update shared fixtures/tests when touching one side.
- **Performance**: Maintain lazy flows, paging, and baseline profiles; avoid extra recompositions or heavy main-thread work.
- **Customisability**: Expose configuration via theming, factories, or style slots rather than hard-coded branching.
- **Logging & analytics**: Use provided logging abstractions; never leak user PII or tokens.

## Style & conventions
- Spotless-enforced Kotlin style (4 spaces, no wildcard imports, licence headers). Run `./gradlew spotlessCheck` in CI parity.
- Compose components follow noun-based naming (`MessageList`, `ChannelListHeader`).
- Use `@OptIn` annotations explicitly; avoid suppressions unless documented.
- Backtick test names (for example: ``fun `message list filters muted channels`()``) for readability; keep helper extensions private/internal.
- Document public APIs with KDoc, including thread expectations and state notes.

## Testing guidance
- Place JVM tests in `src/test/java|kotlin`, Android/UI tests in `src/androidTest` or dedicated UI test modules.
- Compose UI regressions: add Paparazzi snapshots and run `verifyPaparazziDebug`; record Shot baselines when behaviour changes in XML kit.
- Exercise chat flows with provided fakes (`stream-chat-android-test`) and ensure offline ↔ client boundaries are covered.
- For concurrency-sensitive logic (uploads, sync, message state), add deterministic tests using `runTest` + virtual time.
- Update baseline profiles (`baseline-prof.txt`) when start-up or scroll performance changes significantly.

### End-to-end (E2E) tests
E2E tests run a sample app against the mock server (`stream-chat-test-mock-server`) with UiAutomator, driven by fastlane and reported to Allure. Code is split by whether it knows the app under test, and the dependency flows one way: the sample depends on the module, never the reverse.
- `stream-chat-android-e2e-test/` holds app-agnostic infrastructure, reusable by any sample: the mock server client, the outside-world robots (`ParticipantRobot` for the second user, `BackendRobot` for server controls like tokens and cooldown), the JUnit `RetryRule`, and the low-level UiAutomator toolkit (device access, waits, selectors). Package root: `io.getstream.chat.android.e2e.test.*`.
- `{app}-sample/src/androidTest<Flavor>/` holds everything tied to that app's UI: the Page Objects (resource-id selectors), the `UserRobot` that drives the app under test plus its assertion extensions, the test classes, and the app-specific `StreamTestCase` base.
- Rule of thumb: new code that references app screens or resource ids goes in the sample; mock-server, lifecycle, or device helpers that any app could reuse go in the module.
- Today only `stream-chat-android-compose-sample` has E2E tests.

## Documentation & comments
- Update module README, `docs/`, or API docs when altering setup, themes, or sample flows.
- Log deprecations or behavioural shifts in release notes via appropriate PR labels.
- Keep inline comments focused on intent (why), not mechanics; prefer KDoc for public APIs.

## Security & configuration
- Secrets live in `local.properties`/env vars—never commit keys, tokens, or customer data.
- Never commit details of Stream's private backend or internal tooling (see "Public repository").
- Verify `config/quality/` templates before adding new env flags; integrate with Sonar only after approval.
- Sanitise logs and analytics payloads; follow `SECURITY.md` for vulnerability handling.

## PR & release hygiene
- Target `develop`; main mirrors released artifacts. Sync with release owners before touching versioning or publishing scripts.
- Keep commits imperative (`compose: Prevent duplicate typing indicators`) and scoped.
- Include test evidence in PR descriptions: Gradle task output, screenshots/screencasts for UI changes.
- Run `assemble`, relevant tests, and lint tasks locally before pushing. Update documentation alongside feature toggles.

### Quick checklist for agents
- [ ] Confirm the module(s) touched and run their focused Gradle tasks.
- [ ] Maintain binary/API compatibility; document any intentional breakage.
- [ ] Honour offline/state invariants—cover edge cases like retries, reconnections, and message dedupe.
- [ ] Keep Compose/XML parity when modifying shared UI behaviour.
- [ ] Run Spotless, Detekt, and `apiDump` before finishing.
- [ ] Add/refresh unit, UI, or snapshot tests for new behaviour.
- [ ] Label PRs with appropriate release categories (e.g. `pr:breaking-change`) for user-visible changes.
- [ ] Scrub logs/configs for secrets before committing.
