# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

<!-- Release entries will be automatically prepended below this line -->

## [Unreleased]

### Added
- **Tabs and nested navigation (`trapeze-navigation`).** Added `TrapezeTab`, `TrapezeTabBackBehavior`,
  `TrapezeTabState`, `rememberSaveableTabState` (with Android `TrapezeTabState.saver()` persisting
  selected tab, visit history, and per-tab backstacks + overlays across process death),
  `TrapezeTabHost`, reselect-to-root, and cross-tab deep link composition via
  `TrapezeDeepLinkTarget.Tab`.
- **Modal overlays and multi-step modal flows (`trapeze`, `trapeze-navigation`, `trapeze-test`).** Added
  `TrapezePresentationStyle` (`Sheet`, `FullScreenCover`, `Dialog`), `TrapezeNavigator.present`,
  unified `pop()` / `popWithResult(...)` across pushed screens and overlays, recursive Android
  `TrapezeBackStack.saver()` persistence for overlays and modal sub-stacks, pluggable
  `TrapezeOverlayRenderer` (with a zero-Material Compose Foundation/UI default),
  `TrapezeDeepLinkTarget.Overlay`, `NavigationEvent.Present` + `FakeTrapezeNavigator.awaitPresent()`,
  and a Material 3 `ModalBottomSheet` renderer + Quick Summary Sheet in the sample `app`.
- **Declarative path-segment deep linking (`trapeze-navigation`, `trapeze`, `trapeze-test`).** Added
  `TrapezeNavigator.resetRoot(screens)` for synthetic backstacks (preserving root entry identity
  when unchanged and pruning removed entries' results), pre-compiled zero-regex
  `TrapezeDeepLinkRouter` / `TrapezeDeepLinkMatch` / `TrapezeDeepLinkTarget` / `TrapezeDeepLinkRoute`
  with scheme/host allowlisting and deterministic specificity ordering
  (`literal > {param} / :param > * > **`), Android `Intent.toDeepLinkUrl()`, `NavigationEvent.ResetRoot`
  + `FakeTrapezeNavigator.awaitResetRoot()`, and working `mesa://` deep link routes in the sample `app`.
- **Generated API documentation (Dokka → GitHub Pages).** Added Dokka `2.3.0` (Gradle plugin v2)
  to `mesa.kmp.library` with root multi-module aggregation (`:trapeze`, `:trapeze-navigation`,
  `:strata`, `:trapeze-test`) via `./gradlew :dokkaGeneratePublicationHtml` and
  `.github/workflows/docs.yml`, publishing to GitHub Pages on every push to `main`.

### Changed
- **AGP 9 native KMP & built-in Kotlin migration.** Migrated `mesa.kmp.android.library` from the
  deprecated `com.android.library` + `androidTarget` setup to `com.android.kotlin.multiplatform.library`
  (`androidDeviceTest` source sets), dropped `org.jetbrains.kotlin.android` in favor of AGP 9
  built-in Kotlin, removed `android.builtInKotlin=false` and `android.newDsl=false` from
  `gradle.properties`, and updated CI to run `./gradlew connectedAndroidTest`.

## [0.3.0] - 2026-11-30

> Alongside the entries below, this release carries work that landed on `main`
> earlier and was not written up at the time:
>
> - **Kotlin Multiplatform migration** (#30) — `trapeze`, `trapeze-navigation`, `strata` and
>   `trapeze-test` now target Android, JVM, iOS, macOS and wasmJs (plus Linux/Windows native for
>   `strata`). `TrapezeScreen` and `TrapezeNavigationResult` became `expect`/`actual`, extending
>   `Parcelable` only on Android.
> - **`popTo` navigation and targeted message clearing** (#25) — `TrapezeNavigator.popTo(screen)`,
>   `TrapezeMessageManager.clearMessage(id)`, and matching support in `FakeTrapezeNavigator`.
> - Dependency updates across the Kotlin, Compose, AndroidX, Kotest, coroutines and Actions groups.

### Added
- **System back handling.** `NavigableTrapezeContent` pops the backstack on the platform back
  affordance while more than one screen is on the stack, and stays out of the way at the root.
  Opt out with `handleBack = false`. Previously nothing was wired to back at all — on Android
  the back button left the app regardless of how deep the stack was.
- **`TrapezeBackStackEntry`** — each push occupies an entry with a stable id that survives
  configuration changes and process death, exposed via `LocalTrapezeBackStackEntry`.
- `NavigationResultEffect(key) { }` for reacting to a navigation result exactly once.
- **Screen transitions.** `NavigableTrapezeContent` animates between screens, defaulting to
  `TrapezeTransitions.SlideHorizontally` and taking a `transition` written against Compose's own
  `AnimatedContentTransitionScope`. `TrapezeTransitions.Fade` and `.None` ship alongside it. The
  direction handed to a transition is derived from whether the outgoing entry is still on the
  stack, so a `popTo` removing several entries is still one move backward.
- `StrataSubjectInteractor.stop()` and `isActive`; a subscription could previously be started
  but never torn down.
- `StrataInteractor.ambientLoadingDelay` and `defaultTimeout` are overridable per interactor.
- `TrapezeMessage.cause` carries the originating `Throwable` for logging.
- **`rememberRetainedCoroutineScope()`** — a scope held by Compose's `retain` and cancelled on
  retirement. It is the default behind `wrapEventSink`, so work started from an event sink survives
  an Android configuration change and is cancelled when the screen is permanently gone.
  `rememberSaveable` covered state; nothing covered in-flight work. Use Compose's `retain { }`
  directly for retained *values* — MESA does not wrap it.
- CI runs the instrumented test suites on an emulator (API 28 and 34). They had never been
  executed by any workflow.
- **Consumer R8 rules, and a sample that is actually minified.** `trapeze/consumer-rules.pro` was
  a zero-byte file and every module shipped `isMinifyEnabled = false`, so no minified build had
  ever been produced. `TrapezeScreen` and `TrapezeNavigationResult` are `Parcelable` and the
  backstack saver restores them through `Bundle.getParcelable`, which resolves `CREATOR` by name
  — R8 sees no reference and removes it, so a consumer's release build lost its backstack on
  process-death restore. The keep rule now ships with `:trapeze`, and the sample app's release
  variant enables R8 so CI reads those rules on every build.
- The publish workflow verifies the build before pushing artifacts to the registry.
- A `NOTICE` file carrying the project's copyright, the conventional home for any third-party
  notices a future dependency requires.
- **Static analysis and formatting gate.** Added Spotless (`ktlint` + `.editorconfig` + Apache 2.0
  license header enforcement) and Detekt (`config/detekt/detekt.yml`) across all modules, enforced
  by the `Static analysis (Spotless & Detekt)` CI job (`./gradlew spotlessCheck detekt`; run
  `./gradlew spotlessApply` to auto-format).
- **Explicit API mode and ABI validation on all four published modules.** Every exported
  declaration now states its visibility and names its return type, and the compiled ABI is
  recorded under `{module}/api/` and checked on every build. Previously a `public` that
  was never meant to be public was one omitted keyword away, and a breaking signature change
  reached consumers with nothing in the diff to review. `./gradlew updateKotlinAbi` re-records
  the dumps after an intentional change.

### Fixed
- **Published artifacts are now usable by external consumers.** Compose, coroutines and
  `:trapeze` were declared as `implementation` in every library, so they never reached a
  consumer's compile classpath even though their types are all over the public API. They are
  now `api` dependencies.
- **Navigation results are no longer consumed during composition.** `rememberNavigationResult`
  wrote to snapshot state it had just read, which invalidated the calling scope and made the
  result visible for a single, racy composition pass. Consumption now happens in an effect and
  the delivered value is latched.
- **Equal screens no longer share saveable UI state.** `Home → Detail → Home` keyed both `Home`
  entries identically, so the second visit resumed the first's scroll position, text fields, and
  any `rememberSaveable` a StateHolder owned. State is keyed by entry id.
- **Navigation results are scoped to a backstack entry.** Keys lived in one flat map, so two
  features both using `"result"` stole each other's data, and an unconsumed result was never
  collected — it persisted in the map and in the saved-state `Bundle` for the lifetime of the
  backstack. Results are addressed to an entry and discarded when that entry is popped.
- **Backstack restore no longer silently drops entries.** A screen that failed to unparcel was
  skipped, rewriting the user's history into something they never navigated. It now restores the
  longest valid prefix and logs what was dropped.
- **`StrataInteractor.inProgress` is rebuilt around when loading *became* ambient.** The old
  debounce restarted its timer on every change to the in-flight count, so a second background
  refresh starting 4s into the 5s window pushed the indicator out to 9s — and a steady trickle of
  overlapping refreshes deferred it indefinitely. It also debounced whenever any ambient work was
  running, delaying a user-initiated call's spinner by the full 5s. Loading is now projected to
  Idle/User/Ambient before switching, so the delay is anchored to the transition into ambient and
  user-initiated work reports immediately.
- `popWithResult` at the root no longer stores a result that no screen can consume.
- `NavigableTrapezeContent` releases saved state for popped entries even when a push and a pop
  land between two snapshot emissions (previously it only compared backstack size).
- `TrapezeContent` includes `trapeze` and `navigator` in its remember keys, and reports which
  factory is missing when a screen fails to resolve.
- Documented that `Trapeze.UiFactory.create` must return a `@Composable` *function reference*
  (`::FooUi`), not a composable lambda. `TrapezeContent` casts the resolved UI back to its
  concrete type and Kotlin emits a real `CHECKCAST`; a `ComposableLambdaImpl` does not satisfy it,
  so a lambda failed at render time with a `ClassCastException` about `Function4` that gave no
  hint at the cause.
- `strataLaunch`/`strataLaunchWithResult` no longer throw `IllegalStateException` on an
  already-cancelled scope. An event arriving as the composition is torn down is a normal
  outcome; the returned `Job` is simply already cancelled.
- **Draft release workflow no longer fails with HTTP 422.** `publish.yml` passed `--cleanup-tag`
  when deleting existing draft releases, which fail because draft releases have no git tag.
  `--cleanup-tag` is removed and tag values are passed through `env:` instead of inline
  expression interpolation.

### Changed
- **Breaking:** `TrapezeMessage(Throwable)` is removed. The user-facing string must be supplied
  explicitly and the throwable passed as `cause`. Deriving displayed text from
  `throwable.message` made leaking request URLs, query fragments, and file paths into the UI the
  path of least resistance.
- **Breaking:** `TrapezeNavigator.popToRoot()` and `popTo()` are abstract. Their no-op/`false`
  defaults meant a custom navigator silently did nothing.
- **Breaking:** `StrataSubjectInteractor` no longer applies `distinctUntilChanged` to emitted
  values by default; override `distinctValues` to restore it. Filtering unconditionally
  swallowed legitimate repeat emissions.
- **Behavioural:** `rememberNavigationResult` latches the delivered value instead of returning
  it once and then `null`. Code following the documented
  `LaunchedEffect(result) { result?.let { … } }` pattern is unaffected.
- `strataLaunch`/`strataLaunchWithResult` reject a `Job` passed in `context`, which would have
  detached the coroutine from the scope.
- **Behavioural:** `NavigableTrapezeContent`'s `modifier` now applies to the navigation container
  rather than to each screen. Two screens are composed during a transition, so a per-screen
  modifier no longer has a single place to go.
- Shared build configuration moved into `build-logic` convention plugins. `compileSdk`, `minSdk`,
  the Java target, the multiplatform target set and the publishing hookup were hand-repeated in
  every module and had drifted — `minSdk` was 27 in three modules and 28 in five, with no rule
  behind either. It is now a stated policy: 27 for the published libraries, 28 for the sample.
  The conventions are `Plugin<Project>` classes rather than precompiled script plugins, because
  the accessor-generation probe cannot see this build's AGP compatibility flags.
- `AGENTS.md` is now the canonical agent instruction file, kept byte-identical across `CLAUDE.md`,
  `GEMINI.md`, `.junie/guidelines.md`, and `.github/copilot-instructions.md` via
  `scripts/sync-agent-docs.sh`, `.githooks/pre-commit`, and the CI `Agent instructions in sync`
  job. Added `SECURITY.md` and `CONTRIBUTING.md`, and updated `.claude/skills/` to match current
  conventions.
- `trapeze-test` moves to 0.3.0, aligning it with the other modules. It sat at 0.2.0 while the
  library it is built against changed, and the publish workflow skips versions that already
  exist — so it would never have been republished against the reworked `trapeze`.

## [0.2.0] - 2026-03-01

### Added
- **Navigation Result Passing**: Screen B can now return data to Screen A when popping.
  - `TrapezeNavigationResult` marker interface (Parcelable) in `trapeze` module.
  - `TrapezeNavigator.popWithResult(key, result)` method for returning results on pop.
  - `rememberNavigationResult(key)` composable for consuming results in the receiving screen.
  - `LocalTrapezeBackStack` CompositionLocal for internal result access.
  - Results survive configuration changes and process death via `TrapezeBackStack` saver.
  - Results are single-consumption: consumed on first read, returning `null` thereafter.

### Fixed
- Suppressed false-positive `Instantiatable` lint error on `MainActivity` (uses Metro `AppComponentFactory`).
