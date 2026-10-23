# CineApp Java data layer

Package: `com.example.project_final_cinema`.

## Scope and schema

The Movie model follows `C:\Class\App Mobile\cineapp_supabase_schema.sql`,
`public.movies`: UUID ID, nullable text/date fields, integer duration, and
TIMESTAMPTZ creation/update timestamps. Dates/timestamps remain ISO strings at
the network boundary; UI formatting belongs to Frontend.

Publication states in that schema are `DRAFT`, `PUBLISHED`, and `ARCHIVED`.
All three customer movie endpoints explicitly filter `eq.PUBLISHED`.
No schema, grants, RLS policies, or remote data have been modified.

## Files

Production sources under `app/src/main/java/com/example/project_final_cinema/`:

| File | Responsibility |
| --- | --- |
| `network/ApiClient.java` | Shared Retrofit/OkHttp client, configuration, timeouts, authentication headers |
| `session/SessionManager.java` | Access-token expiry, encrypted persistence, logout |
| `data/ApiResult.java` | Success data or typed failure with HTTP status/message |
| `data/RepositoryCallback.java` | One `onResult` callback for success and failure |
| `network/ApiErrorHandler.java` | Safe HTTP/network/timeout/JSON error messages |
| `model/Movie.java` | Gson mapping of all 15 actual movie columns |
| `network/MovieApi.java` | Read-only PostgREST declarations |
| `repository/MovieRepository.java` | Async queries, validation, pagination, missing-film handling |

Existing `ApiClient` and `MovieApi` were updated. `MovieApi.testConnection()` is
retained because the existing MainActivity calls it. Activity/XML/manifest/build
dependencies were not changed by this task. New screens should use the repository.

## Frontend integration

Initialize session support once using an application context, before creating
authenticated requests. Existing calls without initialization remain anonymous.

```java
ApiClient.initialize(applicationContext);
MovieRepository repository = new MovieRepository(
        ApiClient.createService(MovieApi.class));

// Inside a future ViewModel: publish these outcomes to LiveData.
Call<List<Movie>> request = repository.getPublishedMovies(20, 0, result -> {
    if (result.isSuccess()) {
        List<Movie> movies = result.getData();
        // An empty list is a valid result; show the empty state.
    } else {
        String message = result.getMessage();
        ApiResult.ErrorType type = result.getErrorType();
        int status = result.getHttpStatus();
    }
});
```

Other operations:

```java
repository.getMovieById(movieUuid, result -> { /* consume result */ });
repository.searchMovies("Mai", result -> { /* consume result */ });
repository.searchMovies("Mai", 20, 20, result -> { /* next page */ });
```

Page limit: 1–100, default 20; offset must be nonnegative. Ordering is stable:
`release_date.desc.nullslast,id.asc`. Search trims surrounding whitespace and
accepts 1–200 characters. It is a PostgREST `ilike` contains pattern: `%`, `_`,
and `*` are pattern characters, not a literal-only search.

Malformed UUID, blank keyword, or invalid paging returns a validation failure
immediately on the calling thread and returns `null` instead of a Call.
Network callbacks use Retrofit's default Android callback executor (main thread).
No synchronous network calls are made by the repository.

The returned Call is optional for lifecycle cancellation. In `onCleared()`, call
`cancel()` on outstanding non-null requests. Canceled callbacks are suppressed;
Frontend should reset loading state as part of its own cancellation lifecycle.
For parallel requests, retain and cancel each handle separately.

An empty detail query becomes an HTTP-type 404 result. This means no **visible
published** film matched; it cannot distinguish a nonexistent film from one
hidden by RLS. List/search `[]` are success, not errors. Never infer from `[]`
alone that the database is physically empty or that RLS is broken.

## Session contract for the future AuthRepository

```java
SessionManager session = SessionManager.getInstance(applicationContext);
session.updateSession(accessTokenFromSuccessfulAuthResponse);
String currentToken = session.getAccessToken(); // null if absent/expired
session.clearSession(); // logout
```

`updateSession()` checks JWT shape and `exp`; it does not verify the signature.
Only pass a token from a successful Auth response. Supabase verifies signatures
and authorization on requests. Invalid/expired input throws IllegalArgumentException;
secure-storage failure throws IllegalStateException with a safe message, so the
future AuthRepository must map these outcomes instead of marking login successful.

AES-256-GCM encrypts the token; the AES key lives in Android Keystore and the
ciphertext lives in `Context.getNoBackupFilesDir()/session.enc`. AtomicFile avoids
partial writes. Restored/corrupt/undecryptable or expired sessions are removed.
No refresh token, token refresh, login flow, or plaintext fallback was implemented.
Session initialization/storage does small local I/O; future AuthRepository should
perform session writes on its worker executor. Tokens are never logged.

The interceptor reads the current token for each request, so login/logout does
not require rebuilding Retrofit. It sends `apikey` from BuildConfig and adds a
Bearer header only for a present, unexpired token. Configuration requires HTTPS
and an `sb_publishable_` key; no secret/service-role key is used.

Android Keystore reference:
https://developer.android.com/reference/android/security/keystore/KeyGenParameterSpec

PostgREST filtering reference:
https://docs.postgrest.org/en/stable/references/api/tables_views.html

## Verification and reproduction

The existing Gradle daemon configuration selects Java 25. A locally discovered
VS Code JRE lacks `jlink.exe`. The optional init script selects the complete
JetBrains Java 25 toolchain for compilation, without editing team-wide Gradle
configuration. On this machine:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest --no-configuration-cache --console=plain -I scripts/test-data-layer.init.gradle
```

Use the team's normal build command when its JDK is already configured correctly.

Observed results:

- Gradle configuration, Java compile, debug APK assembly: passed with the init script.
- Unit tests: 12 MovieRepository tests plus 1 existing sample test passed.
- Tests exercise real Retrofit/Gson conversion against mocked OkHttp responses;
  no additional test dependency was needed. Covered JSON mapping, filters,
  paging, empty lists, detail success/404, validation, HTTP 400/401/403/404/500,
  malformed/null JSON, timeout, offline, and safe failure messages.
- Real Supabase GETs for published movies, a missing UUID, and title search:
  all HTTP 200, all `[]`. No real movie retrieval has been verified.
- All 15 selected columns were accepted by the live REST endpoint. Schema file
  confirms column types; live OpenAPI metadata requires a secret key, which was
  not requested or used.
- Session instrumentation tests compile. They have NOT run: ADB has no device.
  Hardware/device Keystore persistence and actual authenticated headers remain
  unverified until an emulator/phone and Auth flow are available.
- IDE Gradle Sync was not driven from the IDE; the Gradle configuration/build
  result above is the verified evidence.

With a connected test device, run only the session tests (these clear the test
application's session):

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.project_final_cinema.session.SessionManagerTest' --no-configuration-cache -I scripts/test-data-layer.init.gradle
```

Reports: `app/build/reports/tests/testDebugUnitTest/index.html`.
No seed SQL is needed for the mock tests. No live rows were inserted.
