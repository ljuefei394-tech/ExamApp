import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val envProperties = Properties()
val envFile = rootProject.file(".env")
if (envFile.exists()) {
    envFile.inputStream().use { envProperties.load(it) }
}

/** 按根目录 .env、进程环境变量、调用方默认值的顺序读取构建配置。 */
fun envValue(name: String, defaultValue: String = ""): String {
    return envProperties.getProperty(name)
        ?: System.getenv(name)
        ?: defaultValue
}

/** 转义字符串字面量中的反斜杠和引号，供 Gradle 生成 BuildConfig 字段。 */
fun String.asBuildConfigString(): String {
    return "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

android {
    namespace = "com.example.examapp"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.examapp"
        minSdk = 21 //24
        targetSdk = 33 //36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "GOEASY_HOST", envValue("GOEASY_HOST", "hangzhou.goeasy.io").asBuildConfigString())
        buildConfigField("String", "GOEASY_APPKEY", envValue("GOEASY_APPKEY").asBuildConfigString())
    }

    buildFeatures {
        buildConfig = true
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
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)

    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.9.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.0")

    implementation("androidx.cardview:cardview:1.0.0")
    implementation("io.goeasy:goeasy-client-java:0.1.4")
    implementation("com.google.code.gson:gson:2.10.1")
}
