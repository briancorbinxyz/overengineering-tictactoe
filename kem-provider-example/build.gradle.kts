// JDK21: KEM SPI (JEP 452), a worked example of plugging your own algorithm into the JDK.
//
// The game itself uses the JDK's own ML-KEM (JDK 24, JEP 496) and doesn't depend on this.
// This module keeps the JDK 21-era Kyber provider, built on Bouncy Castle, as an example:
// it isn't published, and Bouncy Castle stays here with it.
plugins {
    id("buildlogic.java-library-conventions")
}

group = "org.xxdc.oss.example"

dependencies {
    // -> JDK API -> Bouncy Castle
    // https://central.sonatype.com/artifact/org.bouncycastle/bcprov-jdk18on
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")

    implementation(project(":api"))
    implementation(project(":tcp-gameserver"))

    // JDK9: Platform Logging (Third-Party)
    // -> JDK API -> SLF4J -> Logback
    testRuntimeOnly("ch.qos.logback:logback-classic:1.5.38")
    testRuntimeOnly("org.slf4j:slf4j-api:2.0.20")
    testRuntimeOnly("org.slf4j:slf4j-jdk-platform-logging:2.0.20")
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.addAll(listOf("--enable-preview"))
}

tasks.named<Test>("test") {
    jvmArgs = listOf("--enable-preview", "--enable-native-access=ALL-UNNAMED", "-XX:+UseZGC")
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
