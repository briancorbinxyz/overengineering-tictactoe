import com.diffplug.gradle.spotless.SpotlessExtension
import org.gradle.api.Project

plugins {
    // Apply the java Plugin to add support for Java.
    java
    // Line and branch coverage of each module by its own tests (reports only, no gate yet)
    jacoco
}

repositories {
    // Use Maven Central for resolving dependencies.
    mavenLocal()
    mavenCentral()
    gradlePluginPortal()
    maven {
        name = "GitHubPackages"
        url = uri("https://maven.pkg.github.com/briancorbinxyz/overengineering-tictactoe")
        credentials {
            username = project.findProperty("gpr.user") as String? ?: System.getenv("GITHUB_ACTOR")
            password = project.findProperty("gpr.key") as String? ?: System.getenv("GITHUB_TOKEN")
        }
    }
}

// Automatic code formatting before compile
tasks.named("compileJava") {
    dependsOn("spotlessApply")
}

// Code formatting (./gradlew spotlessApply)
fun Project.configureSpotless() {
    pluginManager.apply("com.diffplug.spotless")
    
    extensions.configure<SpotlessExtension> {
        java {
            // TODO: Remove once googleJavaFormat understands modern switch expressions
            // Step 'google-java-format' found problem in 'src/main/java/org/xxdc/oss/example/GamePersistence.java':
            // 77:27: error: : or -> expected
            // com.google.googlejavaformat.java.FormatterException: 77:27: error: : or -> expected
            targetExclude(
                "**/AppLite.java",
                "**/AppLiteHttp.java",
                "**/GamePersistence.java",
                "**/GameClient.java",
                "**/**Persona.java",
                "**/PlayerPrinter.java",
                "**/GameContextTest.java",
            )
            googleJavaFormat("1.27.0")
                .reflowLongStrings()
            removeUnusedImports()
        }
        kotlin {
            ktlint()
        }
    }
}
configureSpotless()

dependencies {
    constraints {
        // Define dependency versions as constraints
        implementation("org.apache.commons:commons-text:1.11.0")
    }
    // Property tests (https://docs.proptastic.io), run by TestNG like any other @Test. Not on
    // Maven Central yet: scripts/install-proptastic.sh installs it into the local Maven
    // repository from a pinned commit. Test-only, so the published POMs never name it.
    testImplementation("io.proptastic:proptastic:0.1.0")
}

testing {
    suites {
        // Configure the built-in test suite
        val test by getting(JvmTestSuite::class) {
            // Use TestNG test framework (7.11.0: the version proptastic is tested with)
            useTestNG("7.11.0")
        }
    }
}

// Coverage: each module is measured by its own tests only, never merged across modules, so
// a module's number says what its own tests reach. Reports land in
// build/reports/jacoco/test/ (HTML and XML) after every test run.
jacoco {
    // A release that reads Java 25 class files
    toolVersion = "0.8.14"
}

tasks.named<Test>("test") {
    finalizedBy(tasks.named("jacocoTestReport"))
    // A failed property's message is its report: the shrunk counterexample and how to pin it
    testLogging {
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

tasks.named<JacocoReport>("jacocoTestReport") {
    reports {
        xml.required = true
        html.required = true
    }
}

// The gate: each module's own tests cover at least 90% of its lines, checked by `check` (so by
// `build`). A module leaves classes out only by naming them, each with its reason, in its build
// script:
//
//     extra["coverageExclusions"] = mapOf("org/xxdc/oss/example/GameClient*" to "a load generator")
//
// A key is a class file path under the classes directory, without ".class"; * matches any text.
//
// Never with an annotation on hand-written code: that hides the code from mutation testing too.
val coverageMinimum = "0.90".toBigDecimal()

afterEvaluate {
    @Suppress("UNCHECKED_CAST")
    val excluded = (extra.properties["coverageExclusions"] as Map<String, String>?)?.keys.orEmpty()
    val measured = files(
        the<SourceSetContainer>()["main"].output.classesDirs.files.map { dir ->
            fileTree(dir) { exclude(excluded.map { "$it.class" }) }
        }
    )
    tasks.named<JacocoReport>("jacocoTestReport") {
        classDirectories.setFrom(measured)
    }
    tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
        classDirectories.setFrom(measured)
        violationRules {
            rule {
                limit {
                    counter = "LINE"
                    minimum = coverageMinimum
                }
            }
        }
    }
}

tasks.named("check") {
    dependsOn(tasks.named("jacocoTestCoverageVerification"))
}

val projectVersion by extra("4.0.0")

val jdkVersion = 25
// Apply a specific Java toolchain to ease working on different environments.
java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(jdkVersion)
        // Disable vendor check, enabling use of early access JDKs
        vendor = JvmVendorSpec.AZUL
    }
}

val isSnapshot = false
version = if (isSnapshot) {
    "$projectVersion-jdk${jdkVersion}-SNAPSHOT"
} else {
    "$projectVersion-jdk${jdkVersion}"
}
