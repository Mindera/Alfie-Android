[Stub_local_IP.patch](https://github.com/user-attachments/files/24615309/Stub_local_IP.patch)# Alfie Native Android App

----

This is a repository for an e-commerce Android app template.

## Setup

If you wish to use Alfie-Mock server for BE purposes for real devices, please stub the local IP and allow the connection in network_security_config.xml
Like so: 

ApolloModule.kt:

<img width="1232" height="332" alt="Screenshot 2026-01-14 at 14 28 12" src="https://github.com/user-attachments/assets/28361a1b-9287-4d37-8c50-6c96b1895ff2" />

network_security_config.xml:

<img width="599" height="131" alt="Screenshot 2026-01-14 at 14 29 11" src="https://github.com/user-attachments/assets/7569c01f-36aa-42e9-a513-404a05bbf8b7" />

### Agent skills

Start agent sessions in [Alfie-Home](https://github.com/Mindera/Alfie-Home), which carries the
team's skills for every coding agent. For a Claude Code session started in this repo instead, the
`mattpocock-skills` plugin is pinned in `.claude/settings.json`. Trust the folder in Claude Code,
then install it once per checkout (a version bump is a change to its `"ref"`):

```bash
claude plugin install mattpocock-skills@mattpocock --scope project
```

## Network / GraphQL Setup

The app talks to one GraphQL server, **[Alfie-BFF](https://github.com/Mindera/Alfie-BFF)**, through a
single `ApolloClient` (Apollo service `bff`). Its URL is the current environment's; Dev is
`http://10.0.2.2:4000/graphql`.

### Local development (emulator)

The Android emulator routes `10.0.2.2` to your host machine's `localhost`, so no extra config is needed
when running on the emulator. Clone Alfie-BFF next to this repo and follow its README to start it on
port 4000, then build and run the app on the emulator:

```bash
git clone https://github.com/Mindera/Alfie-BFF.git
```

A BFF started with `AUTH_DISABLED=true` needs no key. To sign a Customer in, start it with an API key
for the `android` channel instead, and give the app that key as its Dev key (see [BFF API key](#bff-api-key)):

```bash
cd ../Alfie-BFF && yarn install && yarn build
PLATFORM=mock BFF_API_KEYS=<your key>:android MOCK_ASSETS_BASE_URL=http://10.0.2.2:4000 \
  BFF_JWT_SECRET=local-mock-placeholder-at-least-32-characters node dist/main
```

### BFF API key

The BFF rejects a request without a valid API key, and takes the calling channel from the key; a
Customer can only sign in through a key with a channel. Signed out, the app sends the current
environment's key on every BFF request as `Authorization: Bearer <key>`. Signed in, it sends the
Customer's token in the same header instead (see [Customer session](#customer-session)). Both come from
one place: `AuthorizationInterceptor` in `:network`. A request that already has an `Authorization`
header keeps it.

Only the Dev environment (`10.0.2.2:4000`, your local BFF) has a key. Set `ALFIE_BFF_API_KEY_DEV` to
any key you started your local BFF with (`BFF_API_KEYS=<key>:android`). The debug menu's **Custom**
environment sends the same key. PreProd and Prod send no key until they are real deployed BFFs
(ALFMOB-384), as on iOS. So no build needs a key, and CI needs no secret for one.

The build reads `ALFIE_BFF_API_KEY_DEV` from the first of these that sets it:

1. A Gradle property: `-PALFIE_BFF_API_KEY_DEV=<key>` on the command line, or a line in
   `~/.gradle/gradle.properties`.
2. An environment variable of the same name.
3. The root `local.properties` (per checkout, git-ignored), e.g. `ALFIE_BFF_API_KEY_DEV=<key>`.

Never put a key in the committed `gradle.properties`. Rebuild after changing the key: it is baked into
`BuildConfig`. Without a key the app sends none, which only a BFF started with `AUTH_DISABLED=true`
accepts.

CI makes a throwaway key per run for the Mock BFF (see [Integration tests](#integration-tests-mock-bff)).
To issue or rotate a key, see the BFF's README, "BFF authentication".

#### Updating the GraphQL schema

Run this when a new operation needs fields the committed schema doesn't have yet. Introspection sends
no API key, so start the BFF with auth off, on the port the task expects:

```bash
cd ../Alfie-BFF && PORT=4000 yarn start:mock
```

Then, from this repo:

```bash
./gradlew :network:downloadBffApolloSchemaFromIntrospection
```

This reads `http://localhost:4000/graphql` and overwrites `network/src/main/graphql/schema-new.graphqls`.
Commit the updated schema file with the operation that needs it.

#### Adding new GraphQL operations

Add `.graphql` files under `network/src/main/graphql/bff/`. Apollo Kotlin generates Kotlin code on
build, in `com.mindera.alfie.graphql.bff`.

### Customer session

`CustomerSessionRepository` (`:domain:repository`, implemented in `:data`) is the only place that knows
the Customer's token. It is the app-wide signed-in or signed-out state, and runs both Sign-in methods,
each followed by `me` in its own operation for the name the Account tab greets:

- Password sign-in: `customerLoginWithPassword`.
- Hosted sign-in (Shopify): `customerLoginStart` gives the platform's page, which the sign-in screen opens in
  an ephemeral Custom Tab. The page returns on the App Link `https://alfie-web.labs.mindera.com/app/sign-in/callback`
  (`SIGN_IN_CALLBACK_HOST`, the Web site, as on iOS), and `customerLoginComplete(code, state)` finishes it.

  ```text
  App Link → HostedSignInCallbackActivity (feature/account manifest, only that path)
    hands code + state to HostedSignInReturns, then brings MainActivity back with CLEAR_TOP: the Custom Tab closes
  SignInScreen resumes → SignInViewModel.onResume
    callback with the started state → customerLoginComplete → back, signed in
    callback with another state, or no code → "Sign-in didn't finish. Try again." (the BFF never sees it)
    no callback → the Shopper closed the page → back, no message
  ```

  The App Link is verified by the Web site's `/.well-known/assetlinks.json`, which must list the signing
  certificate's SHA-256 (`NEXT_PUBLIC_ANDROID_SHA256_CERT_FINGERPRINTS` on Alfie-Web). Until it does, Android
  opens the link in the browser. For a local build, approve it by hand:
  `adb shell pm set-app-links-user-selection --user cur --package <applicationId> true alfie-web.labs.mindera.com`.
  The Mock BFF has no Hosted sign-in: try it against a local BFF with `PLATFORM=shopify`, whose
  `CUSTOMER_LOGIN_REDIRECT_URIS` lists the callback for `android`.

Sign out, from the Account tab, acts at once: it goes signed out, empties the Bag (`BagRepository.clearBag`
forgets the Cart id) and then deletes the token, then calls `customerLogout` with the old token. The device is
signed out even when that call fails, and when the Shopper leaves the screen. The Wishlist is kept.

Sign-in expiry, when the sign-in ends without the Shopper signing out, clears what Sign out clears, without
`customerLogout`, and shows "Your sign-in has expired" with a Sign in action (`SignInExpiryMessage`, on every
screen). The message stays until the Shopper dismisses it or taps Sign in: another snackbar, such as the
refused call's own error, shows over it and it comes back after (`showSnackbarUntilDismissed`). Sign-in never
opens by itself, and the failed call is not replayed.

It runs when a call sent with a customer token gets a 401 carrying `UNAUTHENTICATED`, `ERR_UNAUTHENTICATED` or
`ERR_SESSION_EXPIRED`: `AuthorizationInterceptor` reports the token (`SignInExpiryListener`), and the session
acts only if it is still its token. A 401 on a call sent with the API key, a 500, a timeout or a network error
keeps the Shopper signed in. While the app runs, the BFF alone decides when the token ends, since the device
clock can be wrong.

A session found expired at launch is deleted, with the Cart id, and the app starts signed out with no message.

- The token, its `expiresAt`, the greeting name and the BFF that issued the token live in
  `customer_session.pb`, a DataStore file encrypted with an AES-GCM key kept in the Android Keystore. It
  is excluded from backups and device transfer (`app/src/main/res/xml`), because the key never leaves
  the device.
- A stored session issued by another BFF (after switching environment in the debug menu) counts as signed
  out.
- The BFF client reads the token from the session on every call, so the Bag's cart calls send it too.
  `me` during sign-in is sent with the new token itself (`withCustomerToken`), before the session holds it.
- Calls that carry a password, a token or a Hosted sign-in's code are marked `sensitive()`: the client's logging and Chucker
  skip them. Mark any new one too.
- Sign in on the Mock BFF needs auth on: start it with `BFF_API_KEYS=<key>:android` and build with that
  key as `ALFIE_BFF_API_KEY_DEV`. With `AUTH_DISABLED=true` there is no channel, so no Customer can sign
  in. The seeded Customers and their password are in [Seed anchors](#seed-anchors).

### Real device setup

`10.0.2.2` only works on the emulator. To connect a physical device to a local server:

1. Ensure your device and dev machine are on the **same Wi-Fi network**.
2. Find your machine's local IP (e.g. `192.168.1.42`).
3. In `ApolloModule.kt`, replace the URL resolution with your machine IP temporarily — or use the in-app debug menu to override the server URL at runtime.
4. Allow cleartext traffic to your IP in `network/src/main/res/xml/network_security_config.xml`:

```xml
<domain-config cleartextTrafficPermitted="true">
    <domain includeSubdomains="false">192.168.1.42</domain>
</domain-config>
```

> ⚠️ Never commit hard-coded local IPs or cleartext exceptions targeting non-localhost addresses.

## Integration tests (Mock BFF)

Two **instrumented** suites run against the **Mock BFF**. Neither is part of `testDebugUnitTest`.

- **`integration`**: the `:integration-test` module, a real `ApolloClient` covering `productList`,
  `productDetails`, `relatedProducts` and `searchProducts`.
- **`ui`**: the UI journeys in `app/src/androidTest`, run on the **UI test build** (below).

One command runs both:

```bash
scripts/run-bff-tests.sh
```

It needs an Alfie-BFF checkout at `../Alfie-BFF` (or set `ALFIE_BFF_PATH`), Node with yarn, and the
Android SDK (`ANDROID_HOME`) with the emulator and the Command-line Tools. Then it:

1. **Checks port 4000.** If anything is listening there, it fails straight away and names the PID and
   command.
2. **Gets the `alfie-bff-tests` AVD**, built to the same spec as CI's: `system-images;android-34;aosp_atd`,
   arm64-v8a on Apple Silicon and x86_64 elsewhere. If it's running, the script reuses it and leaves it
   running. If not, the script installs the image (about 590 MB, once), creates the AVD, boots it
   headless without snapshots, and shuts it down at the end. Either way it waits for the boot to
   finish and turns the animation scales off. It ignores every other emulator and device.
3. **Boots the Mock BFF.** It runs `yarn install --frozen-lockfile` and `yarn build`, starts
   `node dist/main` on port 4000 with auth on, a throwaway JWT secret and a throwaway API key for the
   `android` channel (`BFF_API_KEYS=<key>:android`), waits for GraphQL, and prints the BFF SHA. It warns when the checkout is behind `origin/main` or on another branch, and when
   `SeedAnchors.kt` is stale against the checkout's seed anchors (see [Seed anchors](#seed-anchors)).
   Neither warning stops the run, and it never changes the checkout's git state.
4. **Runs the suites** on that AVD in one Gradle call, integration first, built with that key as the
   Dev key: `./gradlew :integration-test:connectedDebugAndroidTest :app:connectedUiTestAndroidTest
   --continue -PALFIE_BFF_API_KEY_DEV=<key>`. Both suites send it, as the app does.
   With `--continue`, a failing integration test doesn't stop the UI journeys from running.
5. **Fails when a suite ran nothing, or the BFF went away mid-run**, even when Gradle passed. Integration
   tests skip themselves when no BFF is reachable, and AGP counts those aborts as a green run. So the
   script fails if any test aborted on an assumption, if either suite executed 0 tests, or if the BFF
   process is gone after Gradle.
6. **Cleans up on exit**, Ctrl-C included: it stops the BFF, and shuts the AVD down if it booted it.

`--only integration` or `--only ui` runs one suite. Each run leaves behind:
- `build/bff-tests/bff.log`, and `build/bff-tests/emulator.log` if it booted the AVD;
- reports in `integration-test/build/reports/androidTests/connected/` and
  `app/build/reports/androidTests/connected/`;
- result XMLs in `integration-test/build/outputs/androidTest-results/connected/debug/` and
  `app/build/outputs/androidTest-results/connected/uiTest/`.

`ALFIE_BFF_START_CMD` replaces the BFF start command (run in the BFF checkout), for example to try a
Live BFF. The suites are written for the Mock BFF only. Set `ALFIE_BFF_API_KEY_DEV` to a key that BFF
accepts; without it, the build's own Dev key is sent. `ALFIE_BFF_API_KEY_DEV` set without
`ALFIE_BFF_START_CMD` is the key the Mock BFF boots with instead of a fresh one, which is how CI
reuses the test APKs it built before the run.

`scripts/tests/run-bff-tests-test.sh` tests the script itself against a stubbed SDK, BFF and Gradle.

**One test class, or a real device:** start the Mock BFF yourself (see
[New BFF — Alfie-BFF (port 4000)](#new-bff--alfie-bff-port-4000) and the BFF's `docs/mock-platform.md`),
then call Gradle directly. Pass a single `class=`: AGP cuts runner arguments at the first comma.

```bash
cd ../Alfie-BFF && yarn install && yarn build
PLATFORM=mock BFF_API_KEYS=local-mock-key:android MOCK_ASSETS_BASE_URL=http://10.0.2.2:4000 \
  BFF_JWT_SECRET=local-mock-placeholder-at-least-32-characters node dist/main   # http://localhost:4000/graphql
```

Pass the same key to Gradle as the Dev key, `-PALFIE_BFF_API_KEY_DEV=local-mock-key` (or set it as in
[BFF API key](#bff-api-key)):

```bash
./gradlew :integration-test:connectedDebugAndroidTest -PALFIE_BFF_API_KEY_DEV=local-mock-key \
  -Pandroid.testInstrumentationRunnerArguments.class=com.mindera.alfie.integrationtest.ProductListIntegrationTest
```

```bash
ANDROID_SERIAL=<the test AVD's serial> ./gradlew :app:connectedUiTestAndroidTest -PALFIE_BFF_API_KEY_DEV=local-mock-key \
  -Pandroid.testInstrumentationRunnerArguments.class=com.mindera.alfie.journey.BrowseJourneyTest
```

⚠️ Every build type installs as `com.mindera.alfie`: without `ANDROID_SERIAL`, this runs on every
connected device, and `clearPackageData` replaces the installed app there and wipes its data.

Run this way, the integration tests skip themselves (JUnit5 `assumeTrue`) when no BFF is reachable. The
UI journeys don't: they fail.

### The UI test build and the journeys

`:app`'s instrumented tests target the `uiTest` build type (`testBuildType = "uiTest"`). It's
debug-derived and never distributed:
- `app/src/uiTest/AndroidManifest.xml` switches Firebase Analytics and Crashlytics collection off from
  the first launch. Debug builds still report.
- It uses `:debug:operational`, like debug, so the environment defaults to DEV (`10.0.2.2:4000`).
- `BuildConfig.SKIP_STARTUP_SCREEN` is true only here: the app opens straight on Home, with no startup
  screen and no startup loaders.

Every journey starts clean. Android Test Orchestrator runs each test in its own instrumentation with
`clearPackageData`, so no Room, DataStore, Glide or Firebase state carries over. A journey:
- uses `createEmptyComposeRule()` and starts the app with `launchMainActivity()`, optionally with a
  deep-link URL, which runs the app's real deep-link path;
- applies `EnUsLocaleRule`, which pins `en_US` before the activity starts. It needs API 33+ (per-app
  locales) and fails the test below that;
- runs the real `AlfieApplication` and Hilt graph, with no Hilt test setup;
- never grants `POST_NOTIFICATIONS`;
- finds nodes by `TestTagConstants` and waits for them with `waitForNode`; it never sleeps.

Notes:
- Tests pin only to the Mock BFF's **seed anchors** (`SeedAnchors` in `:core:test-seed`, named exactly as
  in the BFF's `docs/mock-platform.md`), or to "any item" where the assertion holds for any item. Only
  instrumented test source sets depend on `:core:test-seed`.
- The tests reach the host BFF at `http://10.0.2.2:4000/graphql`. The module's own androidTest manifest
  grants `INTERNET` and allows cleartext to `10.0.2.2` through
  `integration-test/src/androidTest/res/xml/network_security_config.xml`, because the app's config isn't
  packaged into this standalone library test APK.
- Real device: point the tests at your machine's IP instead of `10.0.2.2` (override `BffIntegrationTest.BFF_URL`) and allow cleartext to that IP, per [Real device setup](#real-device-setup).

## Features

----

**work in progress** 🚧

## Architecture

----

This application code base is structured by taking into account the [official architecture guidance](https://developer.android.com/topic/architecture). This means following an MVVM approach to layers, modularisation of the different layers to keep the code as independent as possible, and adherence to the Clean design philosophy.
For the network layer, a GraphQL service will be responsible for handling all our requests, and we will be using Apollo Kotlin as a client on our end.
On the UI side, we are using Compose for every screen and feature.

The application is composed by these main modules:

- App: main application entry-point
- Network: core request logic and generic response handling
- Data: responsible for integrating FPS services
- Domain: contains the business logic and has no dependencies from other modules
- DesignSystem: style system and UI components
- Feature: UI features and screens

## Main tools

- [Compose](https://developer.android.com/jetpack/compose)
- [Kotlin Coroutines](https://developer.android.com/kotlin/coroutines)
- [Hilt](https://dagger.dev/hilt/)
- [Compose Destinations](https://composedestinations.rafaelcosta.xyz)
- [Apollo Kotlin](https://www.apollographql.com/docs/kotlin/)
- [Glide](https://github.com/bumptech/glide)
- [Timber](https://github.com/JakeWharton/timber)

## Development

### Naming

- The interface should have a simple name (`BagRepository`) and the class implementing it should have the `Impl` suffix (`BagRepositoryImpl`)
- Data Models
    - API response models (DTOs) are generated by Apollo Kotlin using the declared `*.graphql` script files, contained within the `data` layer - in this example, the class would be generated as `GetBagQuery.Data`
    - The main model should be a simple name (`Bag`) and be defined in the Domain Layer, exposed from the Data Layer and exposed to the Presentation Layer, to avoid having dependencies on the Domain Layer
    - The UI model should be named with `UI` suffix (`BagUI`) and be used only in the Presentation Layer
- When necessary, Database models should be named with `Entity` suffix (`BagEntity`)

### Apollo Kotlin and GraphQL queries

GraphQL queries are stored in the `data` layer, within the `graphql` directory. Each should be within its own subdirectory, to keep everything as organized as possible. The following is an example of how it should look like:

- graphql
    - account
        - GetUser.graphql
        - UpdateUser.graphql
    - bag
        - GetBag.graphql
        - AddItem.graphql
    - product
        - GetProduct.graphql

### UI

Jetpack Compose is the default for every UI feature and screen.

#### UI Features

Each major app feature should be implemented as a module, so that its screens and ViewModels are completely inaccessible from other feature modules, thus keeping everything properly compartmentalized. An example structure of modules could look like the following:

- feature
    - account
    - bag
    - checkout
    - home
    - pdp
    - wishlist

#### Design system

Theme default values and stylistic options are to be defined in the `designsystem` module, including colors, dimensions, shapes, fonts, etc.

Reusable components such as buttons, badges, loaders, among others, should be implemented on this module, so that they can easily be used in multiple screens whenever necessary.

#### UI standards and organization

Within each feature module, we add everything necessary to connect to the `domain` layer and construct the user interface and experience. This is usually consists in creating some files, which follow some software design patterns:

- UI models: they represent the data to be shown on screen
- Factories: the preferred way to create UI models, generally using data coming from the `domain` layer - avoid the usage of simple mappers, as those become harder to expand upon
- ViewModels: where the state and logic for each screen is handled
- UI screens: where Composables are defined - should only have the logic strictly necessary to show the state, as defined by the ViewModel

### Navigation (Compose Destinations)

[Compose Destinations](https://composedestinations.rafaelcosta.xyz) is the library used to support the navigation in the application.

As of now, Destinations code generation is enabled only for the `:feature:*` modules (through the `alfie.feature` plugin) and the screens should be implemented on those modules. If a screen needs to be implemented on a different module, extra setup will be needed to activate the code generation on that module.

#### Creating a screen that is accessible across the app

1. Create the composable for the screen on the feature module
2. (if has arguments) Create a `*NavArgs` data class on the `argument` package of the `:core:navigation` module with the arguments for that screen
3. Annotate the screen composable with `@Destination`
4. (if has arguments) Pass the previously created `*NavArgs` class on the `navArgsDelegate` parameter of the `@Destination` annotation
5. Run the code generation. This can be achieved by building the project or running `gradle kspDebugKotlin`
6. Add the generated class to the `NavGraphs` object (`:app` module). It is usually added to the `root` nav graph, but new nav graphs can be created
7. Create sub-class for that screen on the `Screen` sealed class (`:core:navigation` module)
    1. If has no arguments, it can be a `data object`
    2. If has arguments, it can be a `data class` with the `args: *NavArgs` as a field
8. On the `DirectionProviderImpl` (`:app` module) add the mapping from the newly created sub-class to the generated Destinations class for that screen

#### Creating a screen that is accessible only on its feature module

Creating a screen accessible only on its feature module is similar to creating a screen with global access (as described on the previous section) but without doing the steps 7 and 8.

On the step 2, the `*NavArgs` class can be created on the feature module instead of the `:core:navigation` module.

#### Creating a bottom sheet

For the library, the bottom sheets are treated as destinations (like the screens). Creating a bottom sheet is similar to creating a screen with a small adaptation on the step 3: the class `DestinationStyleBottomSheet::class` should be passed on the `style` parameter of the `@Destination` annotation.

Dismissing the bottom sheet is as simple as executing `popBackStack()` (or `navigateUp()`) on the `DestinationsNavigator`.

#### Creating a dialog

The dialogs can also be considered destinations by the library. Similarly to the bottom sheets, the style `DestinationStyle.Dialog::class` can be used.

For simple dialogs (e.g. confirmation dialogs with actions) it might be easier to implement them in the normal way instead of creating a destination.

#### Navigating to a destination

1. Inject the `DirectionProvider` on the screen composable and use the `fromScreen` function to get the `Direction` from the `Screen` sub-class
2. Inject the `DestinationsNavigator` on the screen composable and `navigate` to the `Direction`.

If the destination is on the same module, there is no need to do the step 1, as the Destination class can be used directly on the step 2.

#### Accessing the destination arguments

When using `navArgsDelegate`, the destination arguments can be obtained on the ViewModel through the `SavedStateHandle` (which can be injected with Hilt). The `navArgs()` extension can be used on the `SavedStateHandle` to get the arguments class.

If the destination has no ViewModel, it can be obtained through the `NavBackStackEntry` (which can be injected on the screen composable). The `argsFrom(navBackStackEntry)` function of the destination class can be used to get the arguments.

### Branch naming

The name of the branch should start with the ticket name followed by branch specific name `[JIRA-ticket]_awesome_feature`

### Branch organization

Branches should be contained in subdirectories (`feature/`, `bugfix`, `chore` `release/` or `hotfix/`) making them more manageable and easier to organize.

- `feature` is the subdirectory for every ticket that adds new code to the repository
- `bugfix` should be used for every bug fix that is not being immediately deployed into production
- `chore` used for simple maintenance tasks which do not require going through QA
- `release` is to be used only when creating new app versions
- `hotfix` is intended for bug fixes which will be applied to production as soon as possible

### [Commit message convention](#commit-message-convention)

Taking [these guidelines](https://www.droidcon.com/2023/03/03/code-commit-guidelines-using-conventional-commits/?mc_cid=7ab4ab9cf7&mc_eid=298006f88a) as a reference, the commit message should represent the nature of the work as well as the ticket associated with it, so it is easier to later on understand the context in which the change was done.

The template of the commit message is `{[JIRA-ticket]} {desc}` and as an example of a feature commit associated with ticket `XXAA-1` it would be `[XXAA-1] Awesome feature boilerplate`

### Workflow

#### Peer Review

- A pull request needs at least 2 approvals before being sent for testing by QAs or merged
- If there are enough approvals but there are pending comments, those need to be addressed and resolved before testing or merging
- In case of UI additions or changes, please try to add a screenshot, video or GIF to make it easier to understand
- Always add a comment explaining the context of the work
- Squash merge cleaning up message history if needed and follow the [commit message convention](#commit-message-convention) as specified above
- If reviewing, you are responsible for resolving the discussions if you're OK with the reply or changes done
- If MR owner, reply with "Done" or react with :thumbsup: and avoid resolving the comment since it will resolve the discussion and is harder for the reviewer to pinpoint the changes

#### Git Workflow

Follow the [Gitflow Workflow](https://www.atlassian.com/git/tutorials/comparing-workflows/gitflow-workflow) for creating feature branches as well as managing releases and hotfixes or any other type of work that might be needed

#### Lint

Lint is one of the validation steps for any pull request. For that, the tool [Detekt](#detekt) is used.

The tool configuration can be found in [config/detekt/detekt.yml](config/detekt/detekt.yml). That's where all rules are defined and can be configured.

To run the tool, execute the following Gradle task: `gradle detekt`

When lint fails, follow one of the following approaches:

- Fix the issue pointed by the tool
- You can attempt to fix it automatically with the `--auto-correct` flag - this only works for formatting issues
- If you think the pointed rule should be changed, ask the team and if everyone agrees edit the [configuration file](config/detekt/detekt.yml)
- If you think you have an exception to the rule, either:
    - add it manually to the [baseline file](config/detekt/baseline.xml)
    - automatically generate the baseline file by running the following Gradle task: `gradle detektProjectBaseline`
        - Attention: this will add all the identified issues to the baseline. Make sure to only run this task when the exceptions are the only issues identified.

Besides the `detekt` Gradle task, we suggest using the [Detekt Android Studio plugin](https://plugins.jetbrains.com/plugin/10761-detekt) in order to have the lint warnings in the code (the plugin can
be configured with our configuration file to follow the same rule set).

## CI/CD

----

CI is GitHub Actions (`.github/workflows/`). Gradle steps go through
[Fastlane](https://fastlane.tools/) lanes (`fastlane/Fastfile`) so the workflows stay responsible
only for the flows and steps.

### CI — `ci.yml`

Runs on every PR, in the merge queue, and on pushes to `main` (which warm the Gradle and AVD
caches). A new PR push cancels the previous run. There are no path filters: the two jobs are
required checks on `main` (repo ruleset), and a filtered-out required check never reports.

- [unit-tests]
    - `Static Code Analysis`: `fastlane static_code_analysis` (detekt)
    - `Unit Tests`: `fastlane execute_tests` (`testDebugUnitTest`)

- [bff-tests]
    - Integration suite + UI journeys against the **Mock BFF**, the same run as local:
      `scripts/run-bff-tests.sh` on the `alfie-bff-tests` AVD (`aosp_atd`, API 34, x86_64 in CI)
    - checks out `Mindera/Alfie-BFF` `main` with the `BFF_READ_TOKEN` secret (a read-only,
      expiring PAT; the org GitHub App and Dependabot coverage are follow-up
      [ALFMOB-621](https://mindera.atlassian.net/browse/ALFMOB-621)) and prints the BFF SHA to the
      job summary
    - makes a throwaway BFF API key (`ALFIE_BFF_API_KEY_DEV`, masked in the log), so it needs no
      key secret; the test APKs are built with it and the Mock BFF boots with it
    - builds the test APKs before the emulator starts (`fastlane bff_test_apks`)
    - skipped on fork and Dependabot PRs (they get no secrets); they run it in the merge queue

### CD

- [deploy_debug] (`.github/workflows/deploy_debug.yml`) — on PRs: debug build + Firebase App
  Distribution to the `testers` group. No validation steps; the gates live in `ci.yml`.
- [deploy_beta] (`.github/workflows/deploy_beta.yml`) — on pushes to `main`: detekt + unit tests +
  beta build + Firebase App Distribution to the `Mindera, Alfie` groups.
- A release workflow isn't wired up yet; the `deploy_release` lane exists in the Fastfile.

#### Firebase App Tester Groups

There are different target audiences depending on the type of build we are distributing:

- `testers`: Quality Assurance team will receive (debug builds)
- `Mindera`: will include the `QA` group as well as the rest of the internal Mindera product team (beta builds)
- `Alfie`:  Alfie stakeholders

## Build

----

**work in progress** 🚧

## Testing

We aim to achieve the highest test coverage by area/class responsibility instead of overall project coverage percentage. By doing so, we make sure that we important logic and state handling

- Data
    - DTO to Domain mapping
    - Mappers/Factories
- Domain
    - Use Cases
    - Business logic
    - Mappers/Factories
- Presentation
    - View Model state/events handling

### Testing libraries and tools
- [JUnit 5](https://github.com/mannodermaus/android-junit5)
- [MockK](https://mockk.io/#markdown-toc)
- [Turbine](https://github.com/cashapp/turbine)
- [Fixture](https://github.com/appmattus/kotlinfixture)
- [Kover](https://github.com/Kotlin/kotlinx-kover)

### Code coverage

The code coverage report can be generated by running the task `gradle :app:koverHtmlReportRelease`.

Some filters are being applied in order to have the coverage metrics only for the testable files/classes/functions. If new filters are needed, they can be added on the `AppConventionPlugin.kt` configuration.

## Design tokens

Design tokens are sourced from `Mindera/Alfie-Mobile-Design-Tokens` (W3C DTCG format) and committed as JSON under `designsystem/src/main/assets/design_tokens/`. Generated Kotlin lives in `designsystem/src/main/java/com/mindera/alfie/designsystem/tokens/` (package `com.mindera.alfie.designsystem.tokens`).

**Do not edit the generated files by hand.** Re-run the generator whenever tokens change.

### Updating tokens

```bash
# 1. Pull latest tokens
git -C ../Alfie-Mobile-Design-Tokens checkout main && git -C ../Alfie-Mobile-Design-Tokens pull --ff-only

# 2. Copy updated JSON into the repo
cp ../Alfie-Mobile-Design-Tokens/design-tokens/*.json \
   ../Alfie-Mobile-Design-Tokens/design-tokens/.primitives.alfie-theme.tokens.json \
   ../Alfie-Mobile-Design-Tokens/design-tokens/.documentation.mode-1.tokens.json \
   ../Alfie-Mobile-Design-Tokens/.cycle-allowlist.json \
   ../Alfie-Mobile-Design-Tokens/.broken-ref-allowlist.json \
   designsystem/src/main/assets/design_tokens/

# 3. Re-generate Kotlin
python3 scripts/generate_tokens/generate_design_tokens.py

# 4. Verify compilation
./gradlew :designsystem:compileDebugKotlin

# 5. Commit both JSON + generated Kotlin
```

### Using the new design system

```kotlin
// New token facade (Figma vocabulary)
NewTheme.color.surface.backgroundPrimary
NewTheme.typography.display.large
NewTheme.typography.heading.xSmall
NewTheme.spacing.spacing16
NewTheme.sizing.icon.medium
NewTheme.sizing.radius.soft

// Legacy facade (unchanged — do not migrate yet)
Theme.color.primary.mono900
Theme.typography.heading1
```

See `scripts/generate_tokens/README.md` for full documentation.

## Seed anchors

`SeedAnchors` in `:core:test-seed`
(`core/test-seed/src/main/kotlin/com/mindera/alfie/core/testseed/SeedAnchors.kt`) is generated from
the Mock BFF's published anchors, `src/mock/fixtures/seed-anchors.json` in the sibling Alfie-BFF
checkout. Its header records the BFF commit it was generated from.

**Do not edit it by hand.** It is excluded from detekt. Regenerate it when a test needs an anchor the
BFF has added; the BFF only ever adds anchors, so an older file stays correct and CI doesn't diff it.

```bash
# 1. Bring the BFF checkout up to date (default ../Alfie-BFF; set ALFIE_BFF_PATH to point elsewhere)
git -C "${ALFIE_BFF_PATH:-../Alfie-BFF}" checkout main && git -C "${ALFIE_BFF_PATH:-../Alfie-BFF}" pull --ff-only

# 2. Re-generate Kotlin
python3 scripts/generate_seed/generate_seed_anchors.py

# 3. Verify compilation
./gradlew :core:test-seed:compileDebugKotlin
```

To see whether the committed file is stale without writing it, run the generator with `--check`:
it exits `0` when up to date, `1` when stale (printing the diff), and `2` on an error such as a
missing BFF checkout. `scripts/run-bff-tests.sh` runs this check against its BFF checkout before
every run and warns, without failing, when the file is stale or the check couldn't run.

See `scripts/generate_seed/README.md` for full documentation.
