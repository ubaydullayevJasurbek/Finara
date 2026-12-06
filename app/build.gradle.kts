import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.gms.google.services)
    alias(libs.plugins.firebase.crashlytics)
    // Applied without a version — inherited from the buildscript classpath in the
    // root build.gradle.kts so KSP stays in lockstep with the bumped Kotlin plugin.
    id("com.google.devtools.ksp")
    // Dependency injection (Hilt). KSP bilan, kapt emas.
    id("com.google.dagger.hilt.android")
    id("androidx.navigation.safeargs.kotlin") version "2.9.8"
}

android {
    namespace = "com.ubaydullayev.expensetracker"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.ubaydullayev.expensetracker"
        minSdk = 24
        //noinspection OldTargetApi
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Crashlytics yig'ishi: release'da yoqiq, debug'da o'chiq (pastda) — dev crash'lar
        // dashboardni ifloslamasligi uchun. AndroidManifest.xml dagi meta-data'ga tushadi.
        manifestPlaceholders["crashlyticsEnabled"] = "true"
    }

    // Release imzosi: kalit ma'lumotlari repoga TUSHMAYDI. Loyiha ildizidagi keystore.properties
    // (.gitignore'da) dan o'qiladi. Fayl bo'lmasa, release build imzosiz yig'iladi (xato bermaydi).
    // Eslatma: android {} ichida "java" so'zi Gradle'ning java kengaytmasiga ishora qiladi,
    // shuning uchun Properties fayl boshida import qilingan.
    val keystoreProps = Properties().apply {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8: kodni qisqartirish, obfuskatsiya va ishlatilmagan resurslarni olib tashlash.
            // Qo'shimcha qoidalar: src/main/keepRules/rules.keep
            optimization {
                enable = true
            }
            signingConfigs.findByName("release")?.let { signingConfig = it }
            // R8 mapping faylini Crashlytics'ga yuklash (stack trace'lar o'qiladigan bo'lishi uchun).
            // assembleRelease/bundleRelease paytida uploadCrashlyticsMappingFileRelease ishlaydi.
            configure<CrashlyticsExtension> {
                mappingFileUploadEnabled = true
            }
        }
        debug {
            manifestPlaceholders["crashlyticsEnabled"] = "false"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    //noinspection WrongGradleMethod
    kotlin {
        compilerOptions {
            jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
        }
    }
    buildFeatures {
        viewBinding = true
    }
}

// Room sxemasi har build'da app/schemas/<versiya>.json ga yoziladi (AppDatabase.exportSchema)
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.navigation.fragment)
    // Ekran o'tishlari (Fade, Slide) - material orqali ham keladi, lekin to'g'ridan-to'g'ri ishlatamiz
    implementation(libs.androidx.transition)
    // Prujinali scroll (SpringAnimation)
    implementation(libs.androidx.dynamicanimation)
    // Markaziy bank valyuta kurslari (cbu.uz)
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    // Ilova qulfi: barmoq izi, yuz yoki telefon PIN-kodi
    implementation(libs.androidx.biometric)
    // Dependency injection
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.crashlytics)
    implementation(libs.material)
    testImplementation(libs.junit)
    // Unit testlarda haqiqiy org.json (Android'dagisi testda "not mocked" xatosini beradi)
    testImplementation(libs.org.json)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    implementation(libs.androidx.fragment.ktx)

    // Navigation
    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.androidx.navigation.ui.ktx)

    // Lifecycle
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.savedstate)

    implementation(libs.androidx.viewpager2)
    implementation(libs.material.v1120)

    implementation(libs.dotsindicator)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    implementation(libs.nicebottombar)

// Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)   // Coroutines/Flow uchun
    ksp(libs.androidx.room.compiler)

    // ViewModel + LiveData (Room bilan birga ishlatamiz)
    implementation(libs.androidx.lifecycle.viewmodel.ktx.v270)
    implementation(libs.androidx.lifecycle.livedata.ktx.v270)

    // Coroutines (Room so'rovlarini background thread'da bajarish uchun)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.lottie)

    // Chek skanerlash: matnni telefonning o'zida o'qiydi (internet shart emas)
    implementation(libs.mlkit.text.recognition)

}