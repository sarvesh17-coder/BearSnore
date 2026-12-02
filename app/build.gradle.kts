import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val uploadKeyPropertiesFile = rootProject.file("keystore.properties")
val uploadKeyProperties = Properties()
if (uploadKeyPropertiesFile.exists()) {
    uploadKeyPropertiesFile.inputStream().use { uploadKeyProperties.load(it) }
}

android {
    namespace = "com.bearsnore"
    compileSdk = 36

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = "com.bearsnore"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "2.0"
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    signingConfigs {
        create("release") {
            if (uploadKeyPropertiesFile.exists()) {
                storeFile = file(requireNotNull(uploadKeyProperties.getProperty("storeFile")))
                storePassword = requireNotNull(uploadKeyProperties.getProperty("storePassword"))
                keyAlias = requireNotNull(uploadKeyProperties.getProperty("keyAlias"))
                keyPassword = requireNotNull(uploadKeyProperties.getProperty("keyPassword"))
            }
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
