// 0.6.33 mesh slice 1: protocol core + buffer layer + BLE adapter, ported from Helios's reference (tools/radio_mesh at e39a130).
plugins { id("com.android.library") }
android {
    namespace = "com.skiiwa.bugout.mesh"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
    implementation("org.bouncycastle:bcprov-jdk18on:1.80")   // Ed25519 on every API level (minSdk 26)
    testImplementation("junit:junit:4.13.2")
}
