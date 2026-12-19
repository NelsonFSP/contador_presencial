# AGENTS.md - Repository Standards & Guidelines

This document provides architectural standards, development conventions, and operational guidelines for AI agents and developers working on the `contador_presencial` project.

---

## 1. Project Overview

- **Project Name:** `contador_presencial`
- **Description:** Android application designed to track and count in-person work days.
- **Application Package / Namespace:** `br.com.contador_presencial`
- **Application ID:** `br.com.contador_presencial`
- **Primary Language:** Kotlin (with Jetpack Compose)

---

## 2. Technology Stack & Environment

| Component | Version / Specification | Notes |
|---|---|---|
| **Kotlin** | `2.2.10` | Official code style (`kotlin.code.style=official`) |
| **Android Gradle Plugin (AGP)** | `9.5.1` | AGP 9.x architecture |
| **Gradle** | `9.8.2` | Kotlin DSL (`*.gradle.kts`), configuration cache enabled |
| **Compile SDK / Target SDK** | `37` (Android 17 preview/release 37) | Defined via `release(37)` |
| **Min SDK** | `24` | Android 7.0 (Nougat) |
| **JVM Target / Compatibility** | Java 11 (`JavaVersion.VERSION_11`) | Foojay toolchains resolver convention 1.0.0 |
| **Compose BOM** | `2026.02.01` | Bill of Materials for Compose dependencies |
| **UI Framework** | Jetpack Compose + Material 3 | Full declarative UI stack |
| **Material Icons** | Compose Material Icons Core (`material-icons-core`) | Core vector icons (`ArrowBack`, etc.) |
| **Navigation** | Jetpack Navigation Compose `2.10.2` | Type-safe navigation with Kotlinx Serialization |
| **Serialization** | `kotlinx-serialization-json` `1.7.3` + Kotlin Serialization plugin `2.2.10` | Type-safe route arguments, DTOs & data models |
| **Networking** | Retrofit `3.0.0`, `converter-kotlinx-serialization` `3.0.0`, OkHttp `5.5.1` | Nominatim (OpenStreetMap) geocoding API client |
| **Geofencing & Location** | Google Play Services Location `21.4.0` (`play-services-location`), `kotlinx-coroutines-play-services` `1.11.0` | Local circular geofencing (`GeofencingClient`) with coroutine `Task.await()` |
| **Persistence** | Room `2.8.5` (`room-runtime`, `room-ktx`, `room-compiler`, `room-testing`) | Local SQLite database (`DATABASE_VERSION = 2` with `MIGRATION_1_2`) with KSP `2.3.14` and schema export (`app/schemas`) |
| **Lifecycle & ViewModel** | AndroidX Lifecycle `2.11.1` (`lifecycle-viewmodel-compose`, `lifecycle-runtime-compose`, `lifecycle-viewmodel-ktx`) | UDF state management with `ViewModel` and `StateFlow` |
| **Testing** | JUnit `4.13.2`, `kotlinx-coroutines-test` `1.11.0`, Room Testing `2.8.5`, OkHttp `mockwebserver3` `5.5.1` | JVM unit tests (with MockWebServer) and instrumented Room DAO tests |

---

## 3. Project Directory Structure

```text
contador_presencial/
├── .gitignore
├── AGENTS.md                             # AI Agent instructions and project standards
├── README.md                             # Project overview and introduction
├── .github/workflows/                    # Checks da branch development e geração do APK na main
├── build.gradle.kts                      # Root Gradle build script
├── settings.gradle.kts                   # Project repositories and module declarations
├── gradle.properties                     # JVM and Gradle flags (configuration-cache, UTF-8, etc.)
├── gradle/
│   ├── libs.versions.toml                # Centralized Gradle Version Catalog
│   └── wrapper/                          # Gradle wrapper binaries and properties (9.8.2)
└── app/
    ├── build.gradle.kts                  # App module configuration, plugins, and dependencies
    ├── schemas/                          # Exported Room database schemas (v1, v2) for migrations
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml       # App manifest, permissions (INTERNET, location, BOOT_COMPLETED), receivers
        │   ├── keepRules/
        │   │   └── rules.keep            # AGP 9 combined R8 keep rules
        │   ├── java/br/com/contador_presencial/
        │   │   ├── ContadorPresencialApplication.kt # Application entry point, AppContainer & geofence sync startup
        │   │   ├── MainActivity.kt       # Single activity entry point
        │   │   ├── data/
        │   │   │   ├── local/
        │   │   │   │   ├── converter/RoomTypeConverters.kt # UUID, Periodicidade, Duration converters
        │   │   │   │   ├── dao/          # AutorDao, EnderecoDao, HistoricoVisitasDao
        │   │   │   │   ├── database/AppDatabase.kt # Room database definition (v2), MIGRATION_1_2 & singleton
        │   │   │   │   └── entity/       # AutorEntity, EnderecoEntity, HistoricoVisitasEntity
        │   │   │   ├── mapper/DataMappers.kt # Entity <-> Domain model mappers
        │   │   │   ├── remote/
        │   │   │   │   ├── api/NominatimApi.kt # Retrofit interface for Nominatim /search
        │   │   │   │   ├── dto/NominatimPlaceDto.kt # @Serializable Nominatim response DTO
        │   │   │   │   └── NominatimClientFactory.kt # OkHttp (User-Agent) & Retrofit builder
        │   │   │   └── repository/       # ConfiguracaoRepositoryImpl, GeocodificacaoRepositoryImpl, GeofenceRepositoryImpl, HistoricoVisitasRepositoryImpl
        │   │   ├── di/
        │   │   │   └── AppContainer.kt   # Manual dependency injection container & geofence sync observer
        │   │   ├── domain/
        │   │   │   ├── model/            # Autor, Coordenadas, Endereco, GeocodificacaoException, GeofenceStatus, HistoricoVisitas, ConfiguracaoUsuario, Periodicidade
        │   │   │   ├── repository/       # ConfiguracaoRepository, GeocodificacaoRepository, GeofenceRepository, HistoricoVisitasRepository
        │   │   │   └── util/             # DateFormatters (API 24+ ISO/display date formatting)
        │   │   ├── geofence/
        │   │   │   ├── BootCompletedReceiver.kt      # Re-syncs geofence after device reboot / package replace
        │   │   │   ├── GeofenceBroadcastReceiver.kt  # Handles GEOFENCE_TRANSITION_ENTER via goAsync() + Dispatchers.IO
        │   │   │   ├── GeofenceClientGateway.kt      # GeofencingClient wrapper & mutable PendingIntent
        │   │   │   ├── GeofenceConstants.kt          # Geofence ID, action & responsiveness constants
        │   │   │   ├── GeofenceTransitionHandler.kt  # Pure Kotlin daily-deduplicated enter transition processor
        │   │   │   └── LocationPermissionChecker.kt  # Fine & background location permission checker
        │   │   ├── navigation/
        │   │   │   ├── Routes.kt         # Type-safe navigation routes (@Serializable)
        │   │   │   └── AppNavHost.kt     # AppNavHost definition wiring routes and screens
        │   │   └── ui/
        │   │       ├── components/
        │   │       │   ├── GeofencePermissionHandler.kt # Compose runtime permission & ON_RESUME lifecycle handler
        │   │       │   └── GeofenceStatusCard.kt        # Reusable Material 3 geofence status & action card
        │   │       ├── screens/
        │   │       │   ├── configuration/
        │   │       │   │   ├── ConfigurationScreen.kt    # Configuration screen (Stateful & Stateless)
        │   │       │   │   ├── ConfigurationUiState.kt   # UI state, validation, geocoding, geofence & status models
        │   │       │   │   └── ConfigurationViewModel.kt # ViewModel & ViewModelProvider.Factory
        │   │       │   └── home/
        │   │       │       ├── ContadorScreen.kt         # Home counter screen (Stateful & Stateless)
        │   │       │       └── ContadorViewModel.kt      # Home counter ViewModel, ContadorUiState & Factory
        │   │       └── theme/
        │   │           ├── Color.kt      # Material 3 color definitions (Dark & Light schemes)
        │   │           ├── Theme.kt      # Theme wrapper with dynamic color support (Android 12+)
        │   │           └── Type.kt       # Typography scale and text styles
        │   └── res/                      # Android resources (values, mipmaps, drawables, XML configs)
        ├── test/                         # Local JVM unit tests (JUnit 4, Coroutines Test)
        └── androidTest/                  # Instrumented on-device tests (Compose UI Test, Room, Espresso)
```

---

## 4. Development & Coding Conventions

### 4.1 Dependency Management
- **Single Source of Truth:** All dependencies and plugins must be registered in `gradle/libs.versions.toml`.
- **Naming Pattern:** Use kebab-case for catalog alias names (e.g., `androidx-compose-material3`, `kotlinx-serialization-json`).
- Never hardcode dependency strings or versions in `app/build.gradle.kts`.

### 4.2 Jetpack Compose & UI Guidelines
- **Composable Function Naming:** Composable functions that return `Unit` must use **PascalCase** (e.g., `ContadorScreen`, `ConfigurationScreen`, `StatCard`).
- **Modifier Discipline:**
  - Every reusable composable must accept an optional `modifier: Modifier = Modifier` as its first optional parameter.
  - Apply the passed `modifier` to the root layout element within the composable.
- **Edge-to-Edge:**
  - The app invokes `enableEdgeToEdge()` in `MainActivity.onCreate()`.
  - Always handle window insets properly using `Scaffold`'s `innerPadding` or `Modifier.windowInsetsPadding()`.
- **State Management & UDF:**
  - Follow Unidirectional Data Flow (UDF): hoist state where necessary; pass data down and callbacks/events up (e.g., `onIncrement: () -> Unit`).
  - Use `rememberSaveable` for UI state that must survive configuration changes, or migrate complex state to an `AndroidViewModel` / `ViewModel`.
- **Theme Consistency:**
  - Rely on `MaterialTheme.colorScheme` and `MaterialTheme.typography` rather than hardcoded colors and text styles.
  - Preview composables should wrap components in `Contador_presencialTheme` with `showBackground = true`.

### 4.3 String & Resource Localization
- Extract user-facing text into `app/src/main/res/values/strings.xml`.
- Access strings in composables using `stringResource(R.string.<id>)`.
- Avoid hardcoded user-facing strings in UI functions.

### 4.4 AGP 9 & R8 Keep Rules
- Release builds enable AGP 9 optimization with scoped package optimization:
  ```kotlin
  optimization {
      enable = true
      packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
  }
  ```
- Any custom ProGuard/R8 keep rules should be placed in `app/src/main/keepRules/rules.keep`.

### 4.5 Navigation & Architecture
- **Type-Safe Navigation:**
  - Define all destinations as `@Serializable` data objects or classes conforming to a sealed interface in `navigation/Routes.kt` (e.g., `Route.Home`, `Route.Configuration`).
  - Configure `NavHost` in a standalone composable (`navigation/AppNavHost.kt`) passing explicit navigation lambda callbacks to screens (`onNavigateToConfiguration`, `onNavigateBack`), keeping screen composables decoupled from `NavController`.
- **Screen Architecture & State Hoisting:**
  - Screens must implement the Stateful / Stateless pattern:
    - **Stateful Composable (e.g., `ConfigurationScreen`):** Manages UI state using `rememberSaveable` or `ViewModel` and wires navigation and business callbacks.
    - **Stateless Composable (e.g., `ConfigurationContent`):** Receives UI state values and emits user interaction events upward; wraps UI in `Scaffold` and serves as the target for `@Preview`.
- **Keyboard & Focus Handling:**
  - For text input screens, manage keyboard options (`keyboardType`, `imeAction`) and dismiss or navigate focus via `LocalFocusManager.current` within `keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() })`.
- **Persistence & Clean Data Layer (Room):**
  - Keep Room `@Entity` classes, `@Dao` interfaces, and `AppDatabase` isolated in `data/local/` and expose only `domain/model/` types from repositories to `ViewModel` / UI layers.
  - Perform database I/O off the main thread (`Dispatchers.IO` in repositories) and wrap multi-table writes (`Autor` + `Endereco`) inside `database.withTransaction`.
  - Use `OnConflictStrategy.ABORT` on `@Insert` and explicit `@Update` calls for existing records rather than masking updates with `REPLACE`.
  - Keep `exportSchema = true` in `AppDatabase` (`app/schemas/`) and define explicit `Migration` or `@AutoMigration` strategies when bumping `DATABASE_VERSION`.
- **Geocoding & Remote API (Nominatim / OpenStreetMap):**
  - Keep Retrofit interfaces, OkHttp configuration (`NominatimClientFactory`), and `@Serializable` DTOs isolated in `data/remote/`. Expose only domain types (`Coordenadas`, `GeocodificacaoException`) from `GeocodificacaoRepository`.
  - Send an identifiable `User-Agent` header containing app name, version (`BuildConfig.VERSION_NAME`, enabled via `buildFeatures { buildConfig = true }`), and project contact URL.
  - Trigger geocoding exclusively when saving (**Salvar** / `save()`), automatically when the normalized address key including street, number, neighborhood, city, and `uf` has changed or no coordinates are saved yet.
  - Use a suspending lookup helper (`lookupCoordinates`) returning an explicit result (`Success`, `NoResults`, `Error`) without spawning extra coroutines or persisting on its own; `save()` validates first, awaits the lookup when needed, and persists address + coordinates in a single repository call.
  - Prevent concurrent geocoding/saving operations, avoid duplicate same-address queries, continue persisting on `NoResults` or `Error` while preserving previously saved coordinates, validate finite coordinate ranges (`[-90, 90]` / `[-180, 180]`), propagate `CancellationException`, and display OpenStreetMap attribution (`© OpenStreetMap contributors (ODbL)`) when showing coordinates.
- **Geofencing & Automatic Daily Attendance:**
  - Isolate `GeofencingClient` and `PendingIntent` construction in `geofence/GeofenceClientGateway.kt` and permission checks in `geofence/LocationPermissionChecker.kt`, exposing `GeofenceRepository` (`GeofenceStatus`) to ViewModels/UI.
  - Synchronize geofence registration on app startup (`ContadorPresencialApplication.onCreate()`), on saved configuration/coordinate/radius changes, after `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` (`BootCompletedReceiver`), and when returning from permission prompts/settings (`ON_RESUME`). Always remove active geofences when no valid coordinates are saved.
  - Request `ACCESS_FINE_LOCATION` + `ACCESS_COARSE_LOCATION` first, and request `ACCESS_BACKGROUND_LOCATION` separately on Android 10+ (API 29+) only after foreground precise location is granted, with an app-settings fallback so denied permissions never break the UI.
  - Handle `Geofence.GEOFENCE_TRANSITION_ENTER` in non-exported `GeofenceBroadcastReceiver` using `goAsync()` + `Dispatchers.IO` -> `GeofenceTransitionHandler` -> `HistoricoVisitasRepository.registrarPresencaDiaria`.
  - Enforce **at most 1 presence per day** at both repository (`Mutex` + `existsByDataVisita` inside `database.withTransaction`) and SQLite schema (`UNIQUE` index on `historico_visitas.data_visita`) levels, as well as distinct-date aggregation in `ContadorViewModel`.

---

## 5. Build, Test, and Verification Commands

Execute the following Gradle tasks from the project root using `gradlew` (or `gradlew.bat` on Windows):

The workflow `.github/workflows/main-apk.yaml` builds the debug APK after pushes to `main` and commits it to `artifacts/contador-presencial.apk`. The artifact-only commit is ignored by the workflow trigger to prevent redundant builds.

### 5.1 Compilation & Assembly
```bash
# Assemble debug APK
./gradlew :app:assembleDebug

# Assemble release APK
./gradlew :app:assembleRelease

# Check whole project build
./gradlew check
```

### 5.2 Unit Testing
```bash
# Run local JVM unit tests
./gradlew :app:testDebugUnitTest

# Run specific unit test class
./gradlew :app:testDebugUnitTest --tests "br.com.contador_presencial.ExampleUnitTest"
```

### 5.3 Instrumented & UI Testing
```bash
# Run connected Android instrumentation tests on an active device/emulator
./gradlew :app:connectedDebugAndroidTest
```

### 5.4 Code Analysis & Linting
```bash
# Run Android lint checks
./gradlew :app:lintDebug
```

---

## 6. Guidelines for AI Agents

1. **IDE Safety & File Edits:**
   - Always use IDE-aware file editing tools (`write_file`, `replace_file_content`, `multi_replace_file_content`) to prevent desynchronizing IDE memory buffers.
   - Do not use shell commands (`sed`, `cat >`, echo redirection) to modify project source code.
2. **Context Verification:**
   - Review `gradle/libs.versions.toml` before adding or updating libraries.
   - Check `app/build.gradle.kts` configuration flags before introducing plugins or language features.
3. **Preserve Architecture & Style:**
   - Respect the established package hierarchy (`br.com.contador_presencial`).
   - Maintain idiomatic Kotlin style with concise, type-safe implementations.
   - Keep documentation, comments, and docstrings intact unless directly modified by requirements.
4. **Continuous Documentation Updates (Mandatory):**
   - **Always update both `AGENTS.md` and `README.md`** whenever new features, screens, routes, dependencies, architecture layers, or configurations are implemented or changed.
   - Ensure the project structure tree, version tables, feature checklists, and technical guidelines reflect the latest state of the codebase.
5. **Validation:**
   - Run `:app:assembleDebug` or `:app:testDebugUnitTest` to verify that changes compile cleanly before concluding a task.
