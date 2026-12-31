# UniCheck

[![Platform](https://img.shields.io/badge/platform-Android%2010%2B-3DDC84?logo=android&logoColor=white)](#requirements)
[![Language](https://img.shields.io/badge/language-Java%20%2B%20Kotlin-7F52FF?logo=kotlin&logoColor=white)](#technology-stack)
[![UI](https://img.shields.io/badge/UI-Material%203%20%2B%20Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)](#technology-stack)
[![Backend](https://img.shields.io/badge/backend-Supabase-3ECF8E?logo=supabase&logoColor=white)](supabase/README.md)
[![License](https://img.shields.io/badge/license-not%20specified-lightgrey)](#license)

UniCheck is an Android application for recording and reviewing student attendance
in a university setting. Teachers manage classes and rosters, record attendance
manually or with NFC student cards, and generate PDF reports. Students view their
attendance and schedules. Administrators manage staff accounts and system settings.
Data is stored locally on the device first, and synchronised with a Supabase
(PostgreSQL) backend protected by row-level security.
![logo](https://github.com/cpcdiu/UniCheck-Smart-Student-Attendance-Management-System/blob/c85aedab2bd0183236fd851f81450e581d9b20a2/Screenshot/UniCheck.jpg)
## Contents

- [Features](#features)
- [Architecture](#architecture)
- [Technology stack](#technology-stack)
- [Repository structure](#repository-structure)
- [Requirements](#requirements)
- [Setup](#setup)
- [Configuration](#configuration)
- [Database setup](#database-setup)
- [Running and testing](#running-and-testing)
- [Authentication and authorization](#authentication-and-authorization)
- [Application workflow](#application-workflow)
- [NFC attendance](#nfc-attendance)
- [Security considerations](#security-considerations)
- [Known limitations](#known-limitations)
- [Screenshots](#screenshots)
- [Contributing](#contributing)
- [License](#license)

## Features

**Teachers**
- Create and edit classes (course name and section).
- Maintain a student roster. Students can be added one at a time or imported from
  an `.xlsx` or `.csv` file (column A: student ID, column B: name, one student per row).
- Record attendance per class and date (present or absent), including a bulk
  mark-all action, and edit it later.
- Browse attendance history and export per-class PDF reports.
- Manage a weekly routine and an exam schedule. The database rejects overlapping
  bookings for the same teacher or room.
- Register student NFC cards and record attendance by card tap (see [NFC attendance](#nfc-attendance)).
- Upload local changes to the cloud and restore data after sign-in on a new device.

**Students**
- Sign in and view their dashboard, attendance summary, routine, and exams.

**Administrators**
- Dashboard with teacher and course overviews and attendance ratio views.
- Promote or demote teacher and administrator accounts.
- Edit system settings, such as attendance threshold levels and the study-materials link.

**Accounts**
- Registration, email confirmation through a deep link, and password reset through a deep link.
- Role-based routing after sign-in (teacher, student, administrator).

**Offline operation**
- Attendance, classes, and students are stored in a local SQLite database. The app
  works without a connection after sign-in. Upload and restore are explicit actions.

## Architecture

```mermaid
flowchart LR
    subgraph Device["Android application"]
        UI["Activities (XML/Java)<br/>and Compose screens (Kotlin)"]
        BL["Business logic<br/>(Java, utils, nfc)"]
        DB[("SQLite<br/>DatabaseHelper")]
        SYNC["SyncManager"]
        NET["Retrofit clients<br/>(Auth, REST)"]
        UI --> BL
        BL --> DB
        BL --> SYNC
        SYNC --> DB
        SYNC --> NET
    end
    NET -- "HTTPS, anon key + user JWT" --> API
    subgraph Supabase["Supabase project"]
        API["Auth (GoTrue) and PostgREST"]
        PG[("PostgreSQL<br/>tables, views, functions")]
        RLS["Row-level security policies"]
        API --> PG
        PG --- RLS
    end
```

The app talks to Supabase only over HTTPS. It sends the public anon key and,
after sign-in, the user's access token. It never contains a service-role key.
Access control is enforced in the database by row-level security, not in the
client. See [`supabase/README.md`](supabase/README.md) for the schema.

Key design choices:
- **Local-first persistence.** `DatabaseHelper` owns the SQLite schema (currently version 7).
  Each row has an `uploaded` flag, and sync marks rows only after the server accepts them.
- **Idempotent uploads.** Rows are upserted by client-generated UUIDs.
- **Conflict handling.** A row the server rejects is flagged locally and retried on
  the next upload, so one rejected row cannot block the rest. See [`docs/CONFLICTS.md`](docs/CONFLICTS.md).
- **Mixed UI stack.** Most screens are XML and Java. Splash, login, and the dashboard
  have Jetpack Compose (Material 3) views. Java business logic is shared by both.

## Technology stack

| Area | Technology |
|---|---|
| Language | Java 17 (source and bytecode target), Kotlin 2.0.21 for Compose code |
| Build | Android Gradle Plugin 8.6.0, Gradle 8.14.5 (wrapper), `compileSdk` 35 |
| Platform | `minSdk` 29 (Android 10), `targetSdk` 35 |
| UI | AppCompat, Material Components 1.12.0, Jetpack Compose (BOM 2024.10.01), Material 3, Compose animation |
| Networking | Retrofit 2.11.0, OkHttp 4.12.0, Gson 2.11.0 |
| Security | `androidx.security:security-crypto` (encrypted session storage) |
| Persistence | SQLite (via `SQLiteOpenHelper`) |
| Backend | Supabase Auth (GoTrue) and PostgreSQL with PostgREST and row-level security |
| Documents | Android `PdfDocument` for reports, a custom `.xlsx` reader for imports (no external library) |
| NFC | Android `NfcAdapter` reader mode (NFC-A) |
| Tests | JUnit 4 (JVM), AndroidX Test (instrumented) |

## Repository structure

```text
UniCheck/
├── app/
│   ├── build.gradle                 Module build configuration
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/Unicheck/attendance/tracker/
│       │   │   ├── activities/      Screens (Java)
│       │   │   ├── adapters/        RecyclerView adapters
│       │   │   ├── auth/            Auth request and response models
│       │   │   ├── database/        DatabaseHelper (SQLite schema and queries)
│       │   │   ├── models/          Domain models
│       │   │   ├── network/         Retrofit clients and Supabase REST API
│       │   │   ├── nfc/             Card registration, reader, scan rules
│       │   │   ├── sync/            SyncManager (upload and restore)
│       │   │   ├── ui/              Compose theme, screens, components (Kotlin)
│       │   │   └── utils/           Session, roles, PDF, import, calculations
│       │   └── res/                 Layouts, strings, themes, drawables
│       ├── test/                    JVM unit tests
│       └── androidTest/             Instrumented database tests
├── supabase/                        SQL migrations, verify scripts, Supabase README
├── docs/CONFLICTS.md                Sync conflict policy
├── build.gradle
├── settings.gradle
├── gradle.properties
├── local.properties.example         Template for local configuration
└── gradlew, gradlew.bat, gradle/wrapper/
```

## Requirements

- Android Studio (current stable release).
- JDK 17 or 21. The project compiles to Java 17 bytecode.
- Android SDK Platform 35.
- A Supabase project, hosted or local (see [`supabase/README.md`](supabase/README.md)).
- An Android device or emulator running Android 10 (API 29) or later. NFC hardware
  is optional; the rest of the app does not need it.

## Setup

1. Clone the repository and open the `UniCheck` folder in Android Studio.
2. Copy `local.properties.example` to `local.properties` and fill in the values
   described in [Configuration](#configuration). Android Studio adds `sdk.dir` automatically.
3. Let Gradle sync. Android Studio regenerates `gradle/wrapper/gradle-wrapper.jar` if it is missing.
4. Create the database objects described in [Database setup](#database-setup).
5. Run the `app` configuration on a device or emulator.

## Configuration

The app reads its Supabase settings from `local.properties` at build time and
exposes them through `BuildConfig`. Keep this file out of version control.

| Key | Description | Where to find it |
|---|---|---|
| `sdk.dir` | Path to the Android SDK | Set by Android Studio |
| `SUPABASE_URL` | Project URL, for example `https://<project-ref>.supabase.co` | Supabase Dashboard → Project Settings → API |
| `SUPABASE_ANON_KEY` | Public (anon) API key | Supabase Dashboard → Project Settings → API |

`local.properties.example` shows the expected format with placeholder values.
The service-role key must never be added to this file or to any file in the repository.

Debug builds log HTTP request and response bodies. Release builds do not, because
logging is gated on `BuildConfig.DEBUG`.

## Database setup

The database schema is defined by the SQL files in [`supabase/`](supabase/). Run them in
the order listed in [`supabase/README.md`](supabase/README.md#migration-order), then
complete the one-time dashboard steps in the same file. The app does not work until both are done.

## Running and testing

```bash
# Build a debug APK
./gradlew assembleDebug

# JVM unit tests (registration and scan rules)
./gradlew test

# Instrumented tests (requires a connected device or emulator)
./gradlew connectedDebugAndroidTest

# Lint
./gradlew lint
```

| Test set | Location | What it covers |
|---|---|---|
| `CardRegistryTest` | `app/src/test` | Card registration rules, against an in-memory store |
| `ScanProcessorTest` | `app/src/test` | Attendance scan rules, against an in-memory store |
| `NfcDatabaseRulesTest` | `app/src/androidTest` | Unique-index rules for cards and sessions, on SQLite |

Sync, authentication, row-level security, and the screens are verified only
through the manual procedures listed in [Known limitations](#known-limitations).

## Authentication and authorization

- **Accounts** are created through Supabase Auth. Email confirmation and password
  reset redirect to `unicheck://confirm-email` and `unicheck://reset-password`.
  Both URLs must be added to the project's Redirect URLs list.
- **Sessions** are stored with `EncryptedSharedPreferences`. Expired access tokens
  are refreshed with the stored refresh token.
- **Roles** are `teacher`, `student`, and `admin`, stored in `public.profiles.role`.
  The role decides which dashboard opens and which data the database returns.
- **Authorization** is enforced by row-level security on every table. Each teacher
  sees only their own classes, students, attendance, routines, exams, and NFC data.
  Students see their own records. Administrators have read access across accounts.
  See [`supabase/README.md`](supabase/README.md#row-level-security).

## Application workflow

```mermaid
flowchart TD
    A[Launch] --> B{Valid session?}
    B -- No --> L[Login or register]
    B -- Yes --> R[Resolve role]
    L --> R
    R -- teacher --> T[Teacher dashboard]
    R -- student --> S[Student dashboard]
    R -- admin --> AD[Admin dashboard]
    T --> C[Class detail]
    C --> M[Mark attendance]
    C --> ST[Manage roster and import]
    C --> N[Register NFC cards]
    C --> NA[NFC attendance session]
    T --> U[Upload to cloud]
    U --> SYNC[(Supabase)]
    L -- sign-in as teacher --> RS[Restore classes from cloud]
    RS --> T
```

A teacher records attendance either manually or by card tap. Both paths write to the
same attendance table locally, and an explicit Upload sends the changes to Supabase.

## NFC attendance

- NFC is optional. The app installs and runs without it. Manual attendance always works.
- Cards are read as NFC-A tags. The identifier is the card's UID.
- **A UID is an identifier, not a credential.** It can be read and copied with
  inexpensive hardware, so a card tap does not prove that the holder owns the card.
  The app and the database enforce one active card per identifier and one active card
  per student. Neither prevents cloning. Stronger authentication, such as MIFARE
  DESFire EV3, would replace the `UidCardAuthenticator` class behind the
  `CardAuthenticator` interface without changing the registration or attendance logic.
- Attendance by card is recorded for the current date only.

## Security considerations

- No secret is committed to this repository. `local.properties`, keystores, and
  `.env` files are excluded by `.gitignore`.
- Passwords are not written into saved-instance-state bundles.
- Network traffic is HTTPS only (`usesCleartextTraffic="false"`, network security config).
- Local data is stored in the app's private SQLite database. The app currently allows
  Android backup (`allowBackup="true"`), so local data can be included in device
  backups. Review this before publishing a release (see [Known limitations](#known-limitations)).
- The database security issues found during the review are listed in
  [`supabase/README.md`](supabase/README.md#known-issues). Read them before deploying.

Report security issues privately to the maintainer rather than in a public issue.

## Known limitations

- The build, unit tests, instrumented tests, and migrations have not been verified on
  a clean machine and a fresh Supabase project. Run them before relying on the project.
- Attendance by card supports only the current date and only NFC-A cards.
- Offline sync is started manually. Automatic background sync is not implemented.
- Only three screens use Jetpack Compose. The rest use XML and Java.
- Activity-to-activity transitions use Android defaults.
- Local data is included in Android backups unless `allowBackup` is changed.
- Signed release builds are not configured. The keystore setup is manual.

## Screenshots

| Login | Teacher Dashboard | Attendance | NFC Attendance |
|:---:|:---:|:---:|:---:|
| ![Screenshot 1](https://github.com/cpcdiu/UniCheck-Smart-Student-Attendance-Management-System/blob/84b93c7e01e23a5e84e78ac0feca8ca54c653569/Screenshot/login.jpg) | ![Screenshot 2](https://github.com/cpcdiu/UniCheck-Smart-Student-Attendance-Management-System/blob/84b93c7e01e23a5e84e78ac0feca8ca54c653569/Screenshot/dashboard.jpg) | ![Screenshot 3](https://github.com/cpcdiu/UniCheck-Smart-Student-Attendance-Management-System/blob/84b93c7e01e23a5e84e78ac0feca8ca54c653569/Screenshot/attandance.jpg) | ![Screenshot 4](https://github.com/cpcdiu/UniCheck-Smart-Student-Attendance-Management-System/blob/84b93c7e01e23a5e84e78ac0feca8ca54c653569/Screenshot/nfc_attandance.jpg) |



## Contributing

1. Open an issue to discuss a change before starting larger work.
2. Create a branch from `main`, keep each change focused, and do not commit build output,
   `local.properties`, or any credentials.
3. Run `./gradlew test` and `./gradlew lint`. Run the instrumented tests if you change
   the database or NFC code.
4. If you change the schema, add a new numbered migration in `supabase/` and a matching
   verify script. Do not edit a migration that has already been applied to a shared project.
5. Open a pull request that describes the change and any manual testing you performed.

## License

No license has been specified for this repository. Until one is added, all rights are
reserved by the authors and the code may not be reused, modified, or distributed.
