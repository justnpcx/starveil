plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation("org.connectbot.sshlib:sshlib:0.4.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    testImplementation("org.slf4j:slf4j-nop:2.0.20")
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    useJUnit()
    systemProperty("STARVEIL_SSHD_FIXTURE", System.getenv("STARVEIL_SSHD_FIXTURE") ?: "/tmp/starveil-sshd")
}
