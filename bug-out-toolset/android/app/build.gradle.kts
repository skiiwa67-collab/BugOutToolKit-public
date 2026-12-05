import java.util.Properties
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
// 0.6.14 (Perseus): the TomTom key is NOT compiled into a RELEASE APK. Runtime entry (Settings → Live traffic key, Keystore).
// 0.6.58: DEBUG builds may also take it from the untracked local.properties (tomtom.apiKey) or the TOMTOM_API_KEY env secret,
// for the speed-limit sign. Never committed, never logged. Release always gets "".
// 0.6.75: -PnoTomTomKey builds a keyless tester APK (live traffic off, offline unaffected).
val tomtomKey: String = if (project.hasProperty("noTomTomKey")) "" else Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
    .getProperty("tomtom.apiKey") ?: System.getenv("TOMTOM_API_KEY") ?: ""
android {
    namespace = "com.skiiwa.bugout"
    compileSdk = 37
    testOptions { unitTests.isIncludeAndroidResources = true }   // vc138: Robolectric Compose swipe tests (test-only)
    defaultConfig {
        applicationId = "com.skiiwa.bugout"
        minSdk = 26
        targetSdk = 36
        ndk { abiFilters += listOf("arm64-v8a") }   // Moto G; keeps the native routing lib to one ABI
        versionCode = 143
        versionName = "0.6.97"
        // 0.6.82 (Skippy F-P2-8): commit stamp in the APK
        val gitSha = runCatching { providers.exec { commandLine("git", "rev-parse", "--short=12", "HEAD"); isIgnoreExitValue = true }.standardOutput.asText.get().trim() }.getOrDefault("").filter { it.isLetterOrDigit() }.ifEmpty { "unknown" }
        buildConfigField("String", "GIT_SHA", "\"$gitSha\"")
        // vc126c item 6: NWS User-Agent contact = team address from gradle property btk.teamEmail (never a personal email in git)
        buildConfigField("String", "TEAM_EMAIL", "\"" + ((project.findProperty("btk.teamEmail") as String?) ?: "").filter { it.isLetterOrDigit() || it in "@._-+" } + "\"")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    buildTypes {
        getByName("debug") { buildConfigField("String", "TOMTOM_KEY", "\"" + tomtomKey.filter { it.isLetterOrDigit() } + "\"") }
        getByName("release") { buildConfigField("String", "TOMTOM_KEY", "\"\"") }
    }
}
// 0.6.66 (Helios audit SEV3): AGP 9 only makes host (unit) tests for debug by default; enable them for release too so
// release-only regressions (pass-through ShotOverride, no TomTom key) are tested: ./gradlew testReleaseUnitTest.
androidComponents { beforeVariants(selector().withBuildType("release")) { v ->
    (v as com.android.build.api.variant.HasHostTestsBuilder).hostTests[com.android.build.api.variant.HostTestBuilder.UNIT_TEST_TYPE]?.enable = true } }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.core:core-ktx:1.19.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("org.maplibre.gl:android-sdk:11.13.0")
    implementation("com.google.code.gson:gson:2.11.0")
    // On-device face detection, BUNDLED model (works offline, no Play services model download). ML Kit Terms apply (see docs/PHOTOSHARE-FACES.md).
    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation("io.github.rallista:valhalla-mobile:0.6.4")   // offline Valhalla (MIT); tiles pushed separately, never in the APK
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("net.zetetic:sqlcipher-android:4.19.1@aar")    // 0.6.67 travel history: encrypted DB (Da Vinci v1.2.2a)
    implementation("androidx.sqlite:sqlite:2.7.0")
    implementation("androidx.work:work-runtime-ktx:2.10.1")       // 0.6.20: official-feed polling (FeedWorker)          // vault: BiometricPrompt (fingerprint / device PIN)
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation(project(":mesh"))                               // 0.6.33 mesh slice 1 (OFF by default)
    implementation("org.bouncycastle:bcprov-jdk18on:1.80")        // vault: Argon2id for the recovery phrase
    implementation("com.google.crypto.tink:tink-android:1.17.0")   // vc127 E2E core: X25519 + HKDF + ChaCha20-Poly1305 (vetted lib, no custom crypto)
    testImplementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")
    testImplementation(platform("androidx.compose:compose-bom:2026.02.01"))   // vc138: real swipeUp tests on layers:body (test classpath only, not in the APK)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.robolectric:robolectric:4.16")
}
// Drill harness (tinkabot): ./gradlew :app:drillReport runs the unit tests and prints the PASS/FAIL drill report.
tasks.register("drillReport") {
    dependsOn("testDebugUnitTest")
    val report = layout.buildDirectory.file("reports/drills/drill-report.txt")
    doLast { println(report.get().asFile.readText()) }
}
