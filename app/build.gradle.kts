plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    id("kotlin-kapt")
    id("kotlin-parcelize")
    alias(libs.plugins.google.gms.google.services)

}

android {
    namespace = "com.example.safestarr"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.safestarr"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        multiDexEnabled = true
    }


    buildFeatures {
        viewBinding = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }

    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
}

    dependencies {
        implementation(libs.androidx.core.ktx)
        implementation(libs.androidx.appcompat)
        implementation(libs.material)
        implementation(libs.androidx.activity)
        implementation(libs.androidx.constraintlayout)
        implementation(libs.firebase.storage)
        implementation(libs.firebase.firestore)
        implementation(libs.firebase.auth.ktx)
        implementation(libs.firebase.database.ktx)
        implementation(libs.firebase.functions.ktx)
        implementation(libs.billing.ktx)
        implementation(libs.play.services.appsearch)
        testImplementation(libs.junit)
        androidTestImplementation(libs.androidx.junit)
        androidTestImplementation(libs.androidx.espresso.core)
        implementation(libs.gson)
        implementation(libs.ccp)
        implementation(libs.glide)
        kapt(libs.compiler)
        implementation(libs.play.services.maps)
        implementation(libs.play.services.location)
        implementation(libs.androidx.ui.text.android)
        implementation(libs.play.services.auth)
        implementation(libs.google.firebase.auth.ktx)
        implementation(libs.retrofit)
        implementation(libs.converter.gson)
        implementation("com.squareup.okhttp3:okhttp:4.9.0")
        implementation("com.squareup.okhttp3:logging-interceptor:4.9.0")
        implementation(libs.kotlinx.coroutines.android)
        implementation("com.google.android.flexbox:flexbox:3.0.0")
        implementation("androidx.room:room-runtime:2.7.1")
        kapt("androidx.room:room-compiler:2.7.1")
        implementation("androidx.room:room-ktx:2.7.1")
        implementation("com.google.firebase:firebase-messaging-ktx:24.0.3")
        implementation("androidx.multidex:multidex:2.0.1")
        implementation("io.michaelrocks:libphonenumber-android:8.12.57")
        implementation("com.google.android.libraries.places:places:3.3.0")
        implementation("com.github.bumptech.glide:glide:4.16.0")
        implementation("jp.wasabeef:glide-transformations:4.3.0")
        implementation("com.android.billingclient:billing-ktx:7.0.0")
        implementation("com.google.android.material:material:1.9.0")
        implementation("androidx.core:core-ktx:1.10.0")
        implementation("androidx.appcompat:appcompat:1.6.1")
        implementation("com.mapbox.maps:android:10.18.3")
        implementation("com.mapbox.plugin:maps-annotation:10.18.3")
        implementation("com.mapbox.navigation:android:2.20.4")
        implementation("com.mapbox.navigation:core:2.19.1")
        implementation("com.mapbox.navigation:ui-dropin:2.19.1")
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")


    }


