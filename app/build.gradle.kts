import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

base {
    archivesName.set("AgaBridge")
}

val keystoreProps = Properties()
val keystorePropsFile = rootProject.file("keystore.properties")
if (keystorePropsFile.isFile) {
    keystorePropsFile.inputStream().use { keystoreProps.load(it) }
}
val releaseStorePath = System.getenv("AGABRIDGE_STORE_FILE") ?: keystoreProps.getProperty("storeFile")
val releaseStorePass = System.getenv("AGABRIDGE_STORE_PASSWORD") ?: keystoreProps.getProperty("storePassword")
val releaseKeyAlias = System.getenv("AGABRIDGE_KEY_ALIAS") ?: keystoreProps.getProperty("keyAlias")
val releaseKeyPass = System.getenv("AGABRIDGE_KEY_PASSWORD") ?: keystoreProps.getProperty("keyPassword")
val hasReleaseKeystore = !releaseStorePath.isNullOrBlank()
    && rootProject.file(releaseStorePath).isFile
    && !releaseStorePass.isNullOrBlank()
    && !releaseKeyAlias.isNullOrBlank()
    && !releaseKeyPass.isNullOrBlank()

android {
    sourceSets.getByName("main") {
        java.directories.add("../brand/java")
        res.directories.add("../brand/res")
    }
    namespace = "com.agamen.agabridge"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.agamen.agabridge"
        minSdk = 24
        targetSdk = 36
        versionCode = 5
        versionName = "1.2.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(releaseStorePath!!)
                storePassword = releaseStorePass
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPass
            }
        }
    }

    buildTypes {
        release {
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.zxing.android.embedded)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
