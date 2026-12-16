plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "app.daypath"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.daypath"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "0.4.0"
    }

    signingConfigs {
        // CI passes a fixed keystore so that every build can be installed over the previous one.
        val storePath = System.getenv("DAYPATH_KEYSTORE")
        if (storePath != null) {
            create("personal") {
                storeFile = file(storePath)
                storePassword = System.getenv("DAYPATH_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("DAYPATH_KEY_ALIAS")
                keyPassword = System.getenv("DAYPATH_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("personal")?.let { signingConfig = it }
        }
        release {
            // The Claude SDK relies on reflection (Jackson), so code shrinking stays off.
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("personal") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/INDEX.LIST",
                "META-INF/*.kotlin_module",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            )
        }
    }
    lint { abortOnError = false }
    testOptions { unitTests { isIncludeAndroidResources = true } }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.work:work-runtime-ktx:2.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.anthropic:anthropic-java:3.19.0")
    implementation("io.coil-kt.coil3:coil-compose:3.2.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.2.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.46.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.46.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// The screen and database tests run on the JVM against a copy of Android. Gradle fetches
// that copy like any other dependency, so the tests never download anything themselves.
val androidForTests: Configuration by configurations.creating { isTransitive = false }
dependencies { androidForTests("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7") }
val copyAndroidForTests = tasks.register<Copy>("copyAndroidForTests") {
    from(androidForTests)
    into(layout.buildDirectory.dir("android-for-tests"))
}
tasks.withType<Test>().configureEach {
    dependsOn(copyAndroidForTests)
    systemProperty("robolectric.offline", "true")
    systemProperty("roborazzi.test.record", "true")
    systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("android-for-tests").get().asFile.path)
}
