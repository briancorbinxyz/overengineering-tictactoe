![Over-Engineering TicTacToe](oe-tictactoe.png)

Over-Engineering Tic-Tac-Toe
---

Tic-Tac-Toe in Java deliberately over-engineered to apply features of Java introduced over time.

Developed to pair with the ongoing blog post: [Road to JDK 25 - Over-Engineering Tic-Tac-Toe](https://sympatheticengineering.com/Library/03-Resources/Road-to-JDK-25---Over-Engineering-Tic-Tac-Toe!) also serialized to Medium @ [Road to JDK 25 - Over-Engineering Tic-Tac-Toe On Medium](https://briancorbinxyz.medium.com/list/road-to-jdk-25-d0f656f66a8f)

---

### Algorithms

The following algorithms are used by the AI BOT in this project - for a detailed discussion see [Road to JDK 25 - An Algorithmic Interlude](https://briancorbinxyz.medium.com/over-engineering-tic-tac-toe-an-algorithmic-interlude-8af3aa13173a):

- [Random](https://en.wikipedia.org/wiki/Randomness) See: [Random.java](api/src/main/java/org/xxdc/oss/example/bot/Random.java)
- [Minimax](https://en.wikipedia.org/wiki/Minimax) See: [Minimax.java](api/src/main/java/org/xxdc/oss/example/bot/Minimax.java)
- [Minimax w. Alpha-Beta](https://en.wikipedia.org/wiki/Alpha-beta_pruning) See: [AlphaBeta.java](api/src/main/java/org/xxdc/oss/example/bot/AlphaBeta.java)
- [MaxN](https://en.wikipedia.org/wiki/Maxn_algorithm) See: [MaxN.java](api/src/main/java/org/xxdc/oss/example/bot/MaxN.java)
- [Paranoid](https://en.wikipedia.org/wiki/Paranoid_algorithm) See: [Paranoid.java](api/src/main/java/org/xxdc/oss/example/bot/Paranoid.java)
- [Monte Carlo Tree Search](https://en.wikipedia.org/wiki/Monte_Carlo_method) See [MonteCarloTreeSearch.java](api/src/main/java/org/xxdc/oss/example/bot/MonteCarloTreeSearch.java)

---

### Features

https://openjdk.org/projects/jdk/25/

- **JEP512**:   Compact Source Files and Instance Main Methods
  - See: [AppLite.java](app/src/main/java/org/xxdc/oss/example/AppLite.java) — compact source file with a top-level `main`.
  - How to run: [run_lite.sh](app/scripts/run_lite.sh)
- **JEP511**:   Module Import Declarations
  - See: `AppLiteHttp.java` uses `import module java.net.http;` to simplify imports while using the JDK HTTP client.
    - File: [AppLiteHttp.java](app/src/main/java/org/xxdc/oss/example/AppLiteHttp.java)
    - How to run: [run_lite_http.sh](app/scripts/run_lite_http.sh)
  - Example (jshell):
    ```java
    import module java.net.http;
    var client = HttpClient.newHttpClient();
    var res = client.send(HttpRequest.newBuilder(java.net.URI.create("https://example.com")).build(), HttpResponse.BodyHandlers.ofString());
    System.out.println(res.statusCode());
    ```
- **JEP513**:   Flexible Constructor Bodies
  - Allows statements before `super(...)`. Example: [GameServiceException.java](api/src/main/java/org/xxdc/oss/example/GameServiceException.java) validates `cause` before `super(message, cause)`.
- **JEP506**:   Scoped Values (See: [Game.java](api/src/main/java/org/xxdc/oss/example/Game.java), [GameTest.java](api/src/test/java/org/xxdc/oss/example/GameTest.java))
  - Uses `ScopedValue` to bind a per-play `GameContext` (see: [GameContext.java](api/src/main/java/org/xxdc/oss/example/GameContext.java)) with `id` and `createdAt`, scoped strictly to `play()` execution; verified in tests.
- **JEP514**:   Ahead-of-Time Command-Line Ergonomics (See: [2a_aot_record_create_one_step.sh](app/scripts/2a_aot_record_create_one_step.sh))
  - One-step AOT workflow using `-XX:AOTCacheOutput=app.aot` to record and create in a single invocation. Production runs use `-XX:AOTCache=app.aot` (see: [3a_aot_run.sh](app/scripts/3a_aot_run.sh)).
  - Optional: Set `JDK_AOT_VM_OPTIONS` to pass options that apply only during the cache creation phase.
 - **JEP510**:   Key Derivation Function API (HKDF)
   - Use HKDF-SHA256 (`javax.crypto.KDF`) to derive AES-GCM keys from the Kyber KEM secret (no raw slicing).
   - See: [SecureDuplexMessageHandler.java](tcp-gameserver/src/main/java/org/xxdc/oss/example/transport/SecureDuplexMessageHandler.java)

https://openjdk.org/projects/jdk/24/

- **JEP496**:   Quantum-Resistant Module-Lattice-Based Key Encapsulation Mechanism (See: [SecureKyberServer.java](tcp-gameserver/src/main/java/org/xxdc/oss/example/transport/SecureKyberServer.java), [SecureKyberClient.java](tcp-gameserver/src/main/java/org/xxdc/oss/example/transport/SecureKyberClient.java), [SecureKyberTest.java](tcp-gameserver/src/test/java/org/xxdc/oss/example/transport/SecureKyberTest.java))
  - The game's key exchange uses the JDK's own `ML-KEM-1024`, with no third-party provider.
  - The JDK 21-era Kyber provider built on Bouncy Castle (JEP 452's `KEMSpi`) lives on as a worked example in [kem-provider-example](kem-provider-example/), outside the published modules (See: [KyberKEMSpi.java](kem-provider-example/src/main/java/org/xxdc/oss/example/security/KyberKEMSpi.java), [KyberKEMSpiContractTest.java](kem-provider-example/src/test/java/org/xxdc/oss/example/security/KyberKEMSpiContractTest.java)).
- **JEP485**:   Stream Gatherers (See: [Analyzers.java](api/src/main/java/org/xxdc/oss/example/analysis/Analyzers.java), [StrategicTurningPoint.java](api/src/main/java/org/xxdc/oss/example/analysis/StrategicTurningPoint.java))
  - Custom `Gatherer` discovers strategic turning points while streaming `GameState` history.
- **JEP483**:   Ahead-of-Time Class Loading & Linking (See: [app/scripts/](app/scripts/), e.g., [1_aot_record.sh](app/scripts/1_aot_record.sh), [2_aot_create.sh](app/scripts/2_aot_create.sh), [3a_aot_run.sh](app/scripts/3a_aot_run.sh))
  - Scripts record, generate, and run with AOT class data to improve startup.
- **JEP484**:   Class-File API (See: [NaiveFifoGenerator.java](api/src/main/java/org/xxdc/oss/example/bot/custom/NaiveFifoGenerator.java))
  - Uses the `java.lang.classfile` API to generate a simple bot class at runtime.

https://openjdk.org/projects/jdk/23/

- **JEP467**:   Markdown Documentation Comments	(See: [Player.java](api/src/main/java/org/xxdc/oss/example/Player.java))
  - Uses Markdown-friendly documentation with `@snippet` to embed example usage.
- **JEP474**:   ZGC: Generational Mode by Default
  - Example: Configure ZGC via JVM args in Gradle
    - App: [app/build.gradle.kts](app/build.gradle.kts) — `applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED", "-XX:+UseZGC")`
    - TCP Game Server tests: [tcp-gameserver/build.gradle.kts](tcp-gameserver/build.gradle.kts) — `jvmArgs = listOf("--enable-native-access=ALL-UNNAMED", "-XX:+UseZGC")`
- **JEP471**:   Deprecate the Memory-Access Methods in sun.misc.Unsafe for Removal
  - Not used; examples with standard APIs: FFM ([TicTacToeGameBoard.java](native/src/main/java/org/xxdc/oss/example/interop/TicTacToeGameBoard.java), [TicTacToeLibrary.java](native/src/main/java/org/xxdc/oss/example/interop/TicTacToeLibrary.java)), Cleaner ([TicTacToeGameBoard.java](native/src/main/java/org/xxdc/oss/example/interop/TicTacToeGameBoard.java)), VarHandles ([PlayerIds.java](api/src/main/java/org/xxdc/oss/example/PlayerIds.java)).

https://openjdk.org/projects/jdk/22/

- **JEP454**:	Foreign Function & Memory API (See: [TicTacToeLibrary.java](native/src/main/java/org/xxdc/oss/example/interop/TicTacToeLibrary.java), [TicTacToeGameBoard.java](native/src/main/java/org/xxdc/oss/example/interop/TicTacToeGameBoard.java))
  - Calls native functions via `Linker`/`SymbolLookup`, uses `MemorySegment` and upcall stubs.
- **JEP456**:	Unnamed Variables & Patterns (See: [PlayerPrinter.java](api/src/main/java/org/xxdc/oss/example/PlayerPrinter.java), [GameClient.java](tcp-gameserver/src/main/java/org/xxdc/oss/example/GameClient.java))
  - Demonstrates unnamed catch variables: e.g., `catch (UnknownHostException _)` and `catch (ConnectException _)`.

https://openjdk.org/projects/jdk/21/

- **JEP431**:	Sequenced Collections (See: `history()` in [Game.java](api/src/main/java/org/xxdc/oss/example/Game.java))
  - Uses `SequencedCollection<GameState>` for ordered game history.
- **JEP439**:	Generational ZGC
  - Runtime/flag-level feature; no code changes required here.
- **JEP440**:	Record Patterns (See: [GameContextTest.java](api/src/test/java/org/xxdc/oss/example/GameContextTest.java))
  - Demonstrates record pattern deconstruction and guarded cases in a `switch` over `GameContext`.
- **JEP441**:	Pattern Matching for switch (See: `handleException(...)` in [GameServer.java](tcp-gameserver/src/main/java/org/xxdc/oss/example/GameServer.java))
  - Uses a `switch` with type patterns to handle root causes (e.g., `SocketTimeoutException`).
- **JEP444**:	Virtual Threads (See: [GameServer.java](tcp-gameserver/src/main/java/org/xxdc/oss/example/GameServer.java))
  - Handles many concurrent games using `Thread.ofVirtual()` and `Executors.newThreadPerTaskExecutor`.
- **JEP452**:	Key Encapsulation Mechanism API (See: [KyberKEMSpi.java](kem-provider-example/src/main/java/org/xxdc/oss/example/security/KyberKEMSpi.java))
  - Implements the JCE KEM SPI to integrate ML-KEM with the standard crypto API.

https://openjdk.org/projects/jdk/20/

- No new features

https://openjdk.org/projects/jdk/19/

- No new features

https://openjdk.org/projects/jdk/18/

- **JEP400**:	UTF-8 by Default
  - Source files and runtime default charset assume UTF-8; no special handling required.
- **JEP408**:	Simple Web Server (See: [serve.sh](app/scripts/serve.sh))
  - Uses JDK's built-in `jwebserver` via helper script to serve static files locally; see Quick Start below.
- **JEP413**:	Code Snippets in Java API Documentation (See: [Player.java](api/src/main/java/org/xxdc/oss/example/Player.java))
  - Uses `@snippet` to embed example usage directly in Javadoc.
- **JEP421**:	Deprecate Finalization for Removal (See: [TicTacToeGameBoard.java](native/src/main/java/org/xxdc/oss/example/interop/TicTacToeGameBoard.java))
  - Avoids finalization in favor of `Cleaner` for native resource management.

https://openjdk.org/projects/jdk/17/

- **JEP421**:	Deprecate Finalization for Removal (See: [TicTacToeGameBoard.java](native/src/main/java/org/xxdc/oss/example/interop/TicTacToeGameBoard.java))
  - Uses `Cleaner` over finalization for native resource management.
- **JEP409**:	Sealed Classes (See: [StrategicTurningPoint.java](api/src/main/java/org/xxdc/oss/example/analysis/StrategicTurningPoint.java))
  - `StrategicTurningPoint` is a sealed interface with record implementations.
- **JEP410**:	Remove the Experimental AOT and JIT Compiler
  - Alternative: Use GraalVM Native Image via Gradle (See: [app/build.gradle.kts](app/build.gradle.kts) — `org.graalvm.buildtools.native`)
    - Example tasks: `./gradlew :app:nativeCompile`, `./gradlew :app:nativeRun`
- **JEP415**:	Context-Specific Deserialization Filters (See: [GamePersistence.java](api/src/main/java/org/xxdc/oss/example/GamePersistence.java))
  - Applies an `ObjectInputFilter` before deserialization and uses guarded checks.

---

### Quick Start

- To run the single game application, use the following command: `./gradlew run`

- To run the lite HTTP demo (JEP 511 + java.net.http), use: `app/scripts/run_lite_http.sh`

- If you don't have Java installed on your system you can install it first with [SDKMAN](https://sdkman.io/) to build with a JDK 25 toolchain:

```bash
curl -s "https://get.sdkman.io" | bash

sdk install java 25-zulu

./gradlew run
```

#### Native Image (GraalVM)

- Requires JDK with GraalVM Native Image tooling. This project is configured with the Gradle plugin `org.graalvm.buildtools.native` in `app/build.gradle.kts`.
- Build and run the native image:

```bash
./gradlew :app:nativeCompile
./gradlew :app:nativeRun
```

#### AOT Quick Start (JDK24+)

- Requires a JDK with AOT cache support. For the one-step workflow (JEP 514), use JDK 25+.

- One-step record+create (JDK25+):

```bash
# Create AOT cache in a single invocation (produces app.aot)
app/scripts/2a_aot_record_create_one_step.sh

# Run with the generated AOT cache
app/scripts/3a_aot_run.sh
```

- Two-step workflow (works on JDK24+):

```bash
# 1) Record training configuration
app/scripts/1_aot_record.sh

# 2) Create the AOT cache (produces app.aot)
app/scripts/2_aot_create.sh

# 3) Run with the AOT cache
app/scripts/3a_aot_run.sh
```

- Optional (JEP 514): Pass flags only for the create phase by setting `JDK_AOT_VM_OPTIONS`:

```bash
export JDK_AOT_VM_OPTIONS="-Xms512m -Xmx512m"
app/scripts/2a_aot_record_create_one_step.sh
```

- Benchmark (optional): Requires `hyperfine` (see project page: https://github.com/sharkdp/hyperfine). Ensure you've created the AOT cache first using the steps above (one-step or two-step), then run:

```bash
hyperfine -n standard './scripts/bench.sh' -n aot './scripts/bench.sh --aot'
```

#### Tests and coverage

- Some tests are property tests, written with [proptastic](https://docs.proptastic.io): one `@Test` checks a rule against many drawn inputs, and a failure prints the smallest input that breaks it. proptastic isn't on Maven Central yet, so install it once into your local Maven repository (`~/.m2`) from the commit the build pins: `sh scripts/install-proptastic.sh`. CI does the same.
- `./gradlew test -PskipSigning=true` runs every module's TestNG tests, then writes each module's JaCoCo report to `<module>/build/reports/jacoco/test/` (HTML and XML). Each module is measured by its own tests only, and `check` (so `build`) fails when a module's tests cover less than 90% of its lines. The few classes left out are named, each with its reason, in their module's build script (`coverageExclusions`).
- The api's tests also follow a model of the game written in [Lean](https://lean-lang.org) (`api/models/lean`): the rules written to be read, with theorems Lean checks, and minimax over every line of play. Build it once with `lake build` in that directory ([elan](https://github.com/leanprover/elan) installs Lean); without it, that one test is skipped locally and fails in CI.
- The TCP client's session follows a [TLA+](https://lamport.azurewebsites.net/tla/tla.html) spec (`tcp-gameserver/models/tla/Session.tla`): the build fetches TLC, checks the spec and compares its state graph with `Session.dot`, which the test reads. After changing the spec, copy `tcp-gameserver/build/tlc/Session/Session.dot` over it.
- `python3 scripts/coverage.py` prints the modules' line, branch and instruction coverage as a table. CI adds the same table to each run's summary and keeps the reports as an artifact.

#### Simple Web Server (JEP 408)

- Serve the project directory (e.g., to host `index.html`) using JDK’s built-in `jwebserver` via the helper script `serve.sh` (wraps `jwebserver`). Usage: `serve.sh <port> <directory>`:

```bash
# Serve current directory on port 8000
app/scripts/serve.sh 8000 .
# then open http://localhost:8000
```

---

### Related

- [Over-Engineering Tic-Tac-Toe - CLI](https://github.com/briancorbinxyz/overengineering-tictactoe-cli) Run overengineered tic-tac-toe from the command line
- [Over-Engineering Tic-Tac-Toe - Microservices](https://github.com/briancorbinxyz/overengineering-tictactoe-microservices) Microservice-based version of the project
