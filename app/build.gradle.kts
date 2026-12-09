import java.io.File
import java.util.*
import java.util.Base64

plugins {
    // Apply the application plugin to add support for building a CLI application in Java.
    id("buildlogic.java-application-conventions")
    id("org.graalvm.buildtools.native") version "1.1.20"
    id("com.vanniktech.maven.publish")
    id("signing")
}

group = "org.xxdc.oss.example"

// Left out of the coverage gate, each with its reason (see the convention plugin)
extra["coverageExclusions"] = mapOf(
    "AppLite*" to "a JEP 512 compact source file demo, run by hand",
    "AppLiteHttp*" to "a demo that calls api.github.com before it plays",
)

dependencies {
    implementation(project(":api"))

    // JDK9: Platform Logging (Third-Party)
    // -> JDK API -> SLF4J -> Logback
    runtimeOnly("ch.qos.logback:logback-classic:1.5.38")
    runtimeOnly("org.slf4j:slf4j-api:2.0.20")
    runtimeOnly("org.slf4j:slf4j-jdk-platform-logging:2.0.20")
}

// Allow GraalVM native AOT compilation
graalvmNative {
    binaries {
        all {
            javaLauncher = javaToolchains.launcherFor {
                // NB: On MacOS ARM ARCH the native-image implementation is not available
                // for the versions of GRAAL_VM Community edition - selecting Oracle
                languageVersion = java.toolchain.languageVersion
                vendor = JvmVendorSpec.matching("Oracle")
            }
            // Enable preview features for native-image build and hosted JVM
            buildArgs.add("--enable-preview")
            jvmArgs.add("--enable-preview")
            // Initialize SLF4J JDK platform logging: default to run time, but allow specific
            // SystemLoggerFinder class at build time to avoid image-heap object errors
            buildArgs.add("--initialize-at-run-time=org.slf4j.jdk.platform.logging")
            buildArgs.add("--initialize-at-build-time=org.slf4j.jdk.platform.logging.SLF4JSystemLoggerFinder")
            buildArgs.add("--initialize-at-build-time=org.slf4j.jdk.platform.logging.SLF4JPlatformLoggerFactory")
            buildArgs.add("--initialize-at-build-time=org.slf4j.jdk.platform.logging.SLF4JPlatformLogger")
            // Initialize Logback at run time to avoid opening resources during image build
            buildArgs.add("--initialize-at-run-time=ch.qos.logback")
            // But allow the core logger classes at build time to avoid image-heap object errors
            buildArgs.add("--initialize-at-build-time=ch.qos.logback.classic.Logger")
            buildArgs.add("--initialize-at-build-time=ch.qos.logback.classic.LoggerContext")
            buildArgs.add("--initialize-at-build-time=ch.qos.logback.classic.spi.TurboFilterList")
            // (Optional) Trace for diagnosing remaining instantiations during image build
            // buildArgs.add("--trace-object-instantiation=ch.qos.logback.classic.Logger")
        }
    }
}

application {
    // Define the main class for the application.
    mainClass = "org.xxdc.oss.example.App"
    // JDK22: Foreign Function Interface (FFI)
    // Resolves Warning:
    // WARNING: A restricted method in java.lang.foreign.SymbolLookup has been called
    // WARNING: java.lang.foreign.SymbolLookup::libraryLookup has been called by org.xxdc.oss.example.GameBoardNativeImpl in an unnamed module
    // WARNING: Use --enable-native-access=ALL-UNNAMED to avoid a warning for callers in this module
    // WARNING: Restricted methods will be blocked in a future release unless native access is enabled
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED", "-XX:+UseZGC")
}

tasks.run.configure {
    // Override the empty stream to allow for interactive runs with gradlew run
    standardInput = System.`in`
}

// Convenience task to run the lightweight HTTP+Game demo entrypoint
tasks.register<JavaExec>("runLiteHttp") {
    group = "application"
    description = "Run the AppLiteHttp demo that performs an HTTP GET then plays a game"
    // A compact source file (JEP 512): its class is in the unnamed package
    mainClass.set("AppLiteHttp")
    classpath = sourceSets.main.get().runtimeClasspath
    // Allow interactive input if needed
    standardInput = System.`in`
}

// Install a pre-commit hook to run the Gradle task "spotlessApply" before committing changes.
tasks.register("installGitHook") {
    val projectRootDir = project.rootDir // Capture project.rootDir at configuration time

    doLast {
        val hooksDir = projectRootDir.resolve(".git/hooks")
        val preCommitFile = File(hooksDir, "pre-commit")

        if (!hooksDir.exists()) {
            hooksDir.mkdirs() // Create the hooks directory if it doesn't exist
        }

        if (!preCommitFile.exists()) {
            preCommitFile.writeText(
                """
                #!/bin/sh
                ./gradlew spotlessApply
                """.trimIndent()
            )
            preCommitFile.setExecutable(true)
            logger.lifecycle("Pre-commit hook installed.")
        } else {
            logger.lifecycle("Pre-commit hook already exists.")
        }
    }
}
tasks.named("build") {
    dependsOn("installGitHook")
}

// JEP483: Ahead-of-Time Class Loading & Linking
// Print classpath to more easily enable AOT setup
// java --enable-native-access=ALL-UNNAMED --enable-preview -cp "$(gradle -q printClasspath)" org.xxdc.oss.example.App
//
// https://openjdk.org/jeps/483
// 1. Record AOT Configuration
// java -XX:AOTMode=record -XX:AOTConfiguration=app.aotconf --enable-native-access=ALL-UNNAMED --enable-preview  -cp "$(gradle -q printClasspath)" org.xxdc.oss.example.AppTrainer
// 2. Record AOT Cache
// java -XX:AOTMode=create -XX:AOTConfiguration=app.aotconf -XX:AOTCache=app.aot --enable-native-access=ALL-UNNAMED --enable-preview -cp "$(gradle -q printClasspath)"
// 3. Run the app with the AOT Cache
// java -XX:AOTCache=app.aot -cp "$(gradle -q printClasspath)" --enable-native-access=ALL-UNNAMED --enable-preview org.xxdc.oss.example.AppTrainer
// or
// java -XX:AOTCache=app.aot -cp "$(gradle -q printClasspath)" --enable-native-access=ALL-UNNAMED --enable-preview  org.xxdc.oss.example.App
tasks.register("printClasspath") {
    doLast {
        //val runtimeClasspath = configurations.runtimeClasspath.get().asPath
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

// TODO: Disable preview features on the branch when the next JDK is released
val enablePreviewFeatures = true
val standardArgs = listOf(
    "--enable-native-access=ALL-UNNAMED",
    "-XX:+UseZGC"
)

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

    application {
        applicationDefaultJvmArgs = listOf("--enable-preview")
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
        "tictactoe-app",
        project.version as String?
    )
    pom {
        name.set("tictactoe-app")
        description.set("An Over-Engineered Tic Tac Toe Game App")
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
