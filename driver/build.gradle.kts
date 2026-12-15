// UI Automator runs in its own test host. The signed APK is never instrumented.
plugins { alias(libs.plugins.android.application) }

android {
    namespace = "io.vc9.palmrelay.driver"
    compileSdk = 37
    defaultConfig {
        applicationId = "io.vc9.palmrelay.driver"
        minSdk = 26
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
}

dependencies {
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
