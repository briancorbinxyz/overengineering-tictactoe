import java.security.MessageDigest
import java.util.*
import java.util.Base64

plugins {
    id("buildlogic.java-library-conventions")
    id("com.vanniktech.maven.publish")
    id("signing")
}

group = "org.xxdc.oss.example"

// Left out of the coverage gate, each with its reason (see the convention plugin)
extra["coverageExclusions"] = mapOf(
    "org/xxdc/oss/example/GameClient*" to "a load generator opening 2,000 sockets, run by hand",
)

dependencies {
    // @StepBuilder: the steps a stateful test follows a TLA+ spec by
    testAnnotationProcessor("io.proptastic:proptastic:1.1.0")

    // JDK9: Platform Logging (Third-Party)
    // -> JDK API -> SLF4J -> Logback
    testRuntimeOnly("ch.qos.logback:logback-classic:1.5.38")
    testRuntimeOnly("org.slf4j:slf4j-api:2.0.20")
    testRuntimeOnly("org.slf4j:slf4j-jdk-platform-logging:2.0.20")

    implementation(project(":api"))
}

tasks.named<Test>("test") {
    // JDK22: Foreign Function Interface (FFI)
    // Resolves Warning:
    // WARNING: A restricted method in java.lang.foreign.SymbolLookup has been called
    // WARNING: java.lang.foreign.SymbolLookup::libraryLookup has been called by org.xxdc.oss.example.GameBoardNativeImpl in an unnamed module
    // WARNING: Use --enable-native-access=ALL-UNNAMED to avoid a warning for callers in this module
    // WARNING: Restricted methods will be blocked in a future release unless native access is enabled
    jvmArgs = listOf("--enable-native-access=ALL-UNNAMED", "-XX:+UseZGC")
}

val enablePreviewFeatures = true

val collectorArgs = listOf(
    "-XX:+UseZGC"
)
val standardArgs = listOf(
    "--enable-native-access=ALL-UNNAMED",
) + collectorArgs

tasks.named<Test>("test") {
    jvmArgs = if (enablePreviewFeatures) {
        listOf("--enable-preview") + standardArgs
    } else {
        standardArgs
    }
}

if (enablePreviewFeatures) {
    tasks.withType<JavaCompile>().configureEach {
        options.compilerArgs.addAll(listOf("--enable-preview"))
    }

    tasks.withType<JavaExec>().configureEach {
        jvmArgs("--enable-preview")
    }

    tasks.withType<Javadoc>() {
        (options as StandardJavadocDocletOptions).apply {
            addBooleanOption("-enable-preview", true)
            source = "25"
        }
    }
}

// Publishing
mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    val skipSigning = ((findProperty("skipSigning") as String?)?.toBoolean() == true)
    val signingKey = (findProperty("signingInMemoryKey") ?: findProperty("signing.key")) as String?
    if (!skipSigning && signingKey != null) {
        signAllPublications()
    }

    coordinates (
        project.group as String?,
        "tictactoe-tcp-gameserver",
        project.version as String?
    )
    pom {
        name.set("tictactoe-tcp-gameserver")
        description.set("An Over-Engineered Tic Tac Toe Game Server (TCP)")
    }
}

publishing {
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/briancorbinxyz/overengineering-tictactoe")
            credentials {
                username = findProperty("gpr.user") as String? ?: System.getenv("GITHUB_ACTOR")
                password = findProperty("gpr.key") as String? ?: System.getenv("GITHUB_TOKEN")
            }
        }
    }
}

signing {
    val skipSigning = ((findProperty("skipSigning") as String?)?.toBoolean() == true)
    if (skipSigning) {
        logger.lifecycle("skipSigning=true; skipping signing for publications.")
        return@signing
    }

    val inMemoryKeyBase64 = findProperty("signingInMemoryKeyBase64") as String?
    val inMemoryKeyPlain = (findProperty("signingInMemoryKey") ?: findProperty("signing.key")) as String?
    val inMemoryKey = when {
        !inMemoryKeyBase64.isNullOrBlank() -> String(Base64.getDecoder().decode(inMemoryKeyBase64), Charsets.UTF_8)
        else -> inMemoryKeyPlain
    }
    val inMemoryKeyId = findProperty("signingInMemoryKeyId") as String?
    val inMemoryKeyPassword = (findProperty("signingInMemoryKeyPassword") ?: findProperty("signing.password")) as String?

    if (project.hasProperty("useGpg")) {
        useGpgCmd()
        sign(publishing.publications)
    } else if (!inMemoryKey.isNullOrBlank()) {
        if (!inMemoryKeyId.isNullOrBlank()) {
            useInMemoryPgpKeys(inMemoryKeyId, inMemoryKey, inMemoryKeyPassword)
            sign(publishing.publications)
        } else {
            throw GradleException("In-memory signing key provided but signingInMemoryKeyId is missing. Provide signingInMemoryKeyId or set -PuseGpg or -PskipSigning=true.")
        }
    } else {
        throw GradleException("Signing is required but not configured. Provide -PuseGpg or in-memory signing properties (signingInMemoryKeyBase64 or signingInMemoryKey/signing.key, signingInMemoryKeyId, and signingInMemoryKeyPassword/signing.password), or set -PskipSigning=true to skip.")
    }
}

// Convenience tasks to print/build classpath similar to :app
// Enables scripts to run with: gradle -q :tcp-gameserver:buildClasspath
tasks.register("printClasspath") {
    doLast {
        val runtimeClasspath = sourceSets.main.get().runtimeClasspath.asPath
        println(runtimeClasspath)
    }
}

// NB: AOT cache cannot be created if there are non-empty directories in the classpath
tasks.register("buildClasspath") {
    dependsOn("jar") // Ensure the JAR is built before printing the classpath
    doLast {
        val jarPath = tasks.named("jar").get().outputs.files.singleFile.absolutePath
        val runtimeClasspath = configurations.runtimeClasspath.get().asPath
        println("$jarPath:$runtimeClasspath")
    }
}

// The session's TLA+ spec (models/tla/Session.tla), which SessionSpecTest follows. TLC, the TLA+
// model checker, pinned by version and checksum, checks the spec and dumps its state graph; `check`
// fails when the graph the test reads (models/tla/Session.dot) isn't the one TLC dumps.
val tlaToolsVersion = "1.7.4"
val tlaToolsSha256 = "936a262061c914694dfd669a543be24573c45d5aa0ff20a8b96b23d01e050e88"
val tlaTools = layout.buildDirectory.file("tools/tla2tools-$tlaToolsVersion.jar")

val fetchTlaTools by tasks.registering {
    description = "Fetches TLC, the TLA+ model checker, and checks its checksum."
    outputs.file(tlaTools)
    doLast {
        val jar = tlaTools.get().asFile
        if (!jar.exists()) {
            jar.parentFile.mkdirs()
            uri("https://github.com/tlaplus/tlaplus/releases/download/v$tlaToolsVersion/tla2tools.jar")
                .toURL()
                .openStream()
                .use { input -> jar.outputStream().use { input.copyTo(it) } }
        }
        val sha256 = MessageDigest.getInstance("SHA-256").digest(jar.readBytes())
            .joinToString("") { "%02x".format(it) }
        check(sha256 == tlaToolsSha256) { "tla2tools.jar's sha256 is $sha256, not $tlaToolsSha256" }
    }
}

val tlaModels = layout.projectDirectory.dir("models/tla")
val followedDir = layout.buildDirectory.dir("tlc-followed/Session")
val tlcDir = layout.buildDirectory.dir("tlc/Session")

// The spec with the history variable `last` a stateful test follows it by (proptastic's tool)
val followedSpecSession by tasks.registering(JavaExec::class) {
    description = "Writes Session.tla with the history variable a stateful test follows it by."
    inputs.files(fileTree(tlaModels) { include("Session.tla", "Session.cfg") })
    outputs.dir(followedDir)
    classpath(sourceSets.test.map { it.runtimeClasspath })
    mainClass.set("io.proptastic.tla.Followed")
    args("models/tla/Session.tla", "models/tla/Session.cfg", followedDir.get().asFile.path)
}

val tlcSession by tasks.registering(JavaExec::class) {
    description = "Model-checks Session.tla, as the test follows it, and dumps its state graph."
    dependsOn(fetchTlaTools, followedSpecSession)
    inputs.files(followedSpecSession)
    outputs.dir(tlcDir)
    classpath(tlaTools)
    mainClass.set("tlc2.TLC")
    jvmArgs("-DTLA-Library=" + tlaModels.asFile.path)
    workingDir = followedDir.get().asFile
    args(
        "-deadlock", "-workers", "1", "-fp", "1",
        "-metadir", tlcDir.get().dir("states").asFile.path,
        "-config", "SessionFollowed.cfg",
        "-dump", "dot,actionlabels", tlcDir.get().file("Session").asFile.path,
        "SessionFollowed",
    )
}

val tlcCheckSession by tasks.registering {
    description = "Fails when models/tla/Session.dot isn't the graph TLC dumps."
    group = "verification"
    dependsOn(tlcSession)
    val dumped = tlcDir.map { it.file("Session.dot") }
    val committed = file("models/tla/Session.dot")
    inputs.files(dumped, committed)
    doLast {
        val lines = { path: File -> path.readLines().sorted() }
        check(lines(dumped.get().asFile) == lines(committed)) {
            "models/tla/Session.dot isn't what TLC dumps: copy build/tlc/Session/Session.dot over it"
        }
    }
}
tasks.named("check") { dependsOn(tlcCheckSession) }

// A failure that doesn't follow the spec runs TLC to say which invariants the client's state keeps
tasks.named<Test>("test") {
    dependsOn(fetchTlaTools)
    environment("PROPTASTIC_TLC", tlaTools.get().asFile.path)
}
