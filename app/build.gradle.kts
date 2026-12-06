plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
// Only the official production target is supported.
val targetEnvironment = providers.gradleProperty("namyranEnvironment").orElse("production").get()
require(targetEnvironment == "production") { "Unsupported Namyran environment" }
val targetHost = "namyranservice.ir"

android {
    namespace = "ir.namyranservice.customer"
    compileSdk = 36
    defaultConfig {
        applicationId = "ir.namyranservice.customer"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 26
        targetSdk = 35
        versionCode = 26
        versionName = "0.5.5-" + targetEnvironment
        buildConfigField("String", "API_BASE_URL", "\"https://$targetHost/wp-json/\"")
        buildConfigField("String", "API_HOST", "\"$targetHost\"")
        buildConfigField("String", "ENVIRONMENT", "\"$targetEnvironment\"")
        manifestPlaceholders["appLabel"] = "نامیران سرویس"
        buildConfigField("boolean", "BACKEND_ENABLED", "true")
    }
    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:34.0.0"))
    implementation("com.google.firebase:firebase-messaging")
    testImplementation("junit:junit:4.13.2")
    val composeBom = platform("androidx.compose:compose-bom:2025.12.00")

    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation(composeBom)
    implementation("com.google.android.gms:play-services-auth-api-phone:17.4.0")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material:material-icons-extended")

    debugImplementation("androidx.compose.ui:ui-tooling")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

