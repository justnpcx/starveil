plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

android {
    namespace = "com.justnpcx.starveil.feature.ssh"
    compileSdk = 36

    defaultConfig {
        minSdk = 29
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    sourceSets {
        // MigrationTestHelper / instrumented tests read the exported schemas.
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

ksp {
    // Every schema change is reviewable in git; 1.json is committed.
    arg("room.schemaLocation", "$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)

    // Task book §工程总则: :feature:ssh depends only on core:ui and core:model.
    implementation(project(":core:ui"))
    implementation(project(":core:model"))

    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.android)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    ksp(libs.hilt.compiler)

    // Independent encrypted database (starveil-ssh.db).
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.sqlcipher.android)
    implementation(libs.bouncycastle.prov)
    implementation(libs.datastore.preferences)
    implementation(libs.coroutines.core)
    implementation(libs.coroutines.android)

    // SSH client (cbssh) — task book S0 selection; B brings the connection layer.
    implementation(libs.sshlib)
    // sshlib forwards direct-tcpip streams through ktor ByteRead/WriteChannel; expose
    // ktor-io at compile time (same artifact/version sshlib already ships at runtime).
    implementation(libs.ktor.io)
    // Terminal renderer/input engine — vendored termlib 0.1.0 (third_party/termlib).
    implementation(project(":third_party:termlib"))
    // sshlib ships Tink at runtime; used for pure-Java Ed25519 Signature on API < 33.
    implementation(libs.tink)
    // Key vault gate: BiometricPrompt with device-credential fallback.
    implementation(libs.androidx.biometric)
    // Pairing QR rendering/scanning (already shipped by :feature:profiles / :app).
    implementation(libs.zxing.android.embedded)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.junit)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.room.testing)
}
