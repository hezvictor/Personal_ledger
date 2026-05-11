import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt")
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use(::load)
    }
}

fun localProperty(name: String, defaultValue: String = ""): String {
    return localProperties.getProperty(name, defaultValue)
}

fun String.asBuildConfigValue(): String {
    return "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

android {
    namespace = "com.hzvictory.zhenghe"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.hzvictory.zhenghe"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "AI_BASE_URL", localProperty("AI_BASE_URL").asBuildConfigValue())
        buildConfigField("String", "AI_MODEL", localProperty("AI_MODEL").asBuildConfigValue())
        buildConfigField(
            "String",
            "AI_PARSE_MODEL",
            localProperty("AI_PARSE_MODEL", localProperty("AI_MODEL", "qwen-plus")).asBuildConfigValue()
        )
        buildConfigField(
            "String",
            "AI_ASR_MODEL",
            localProperty("AI_ASR_MODEL", "qwen3-asr-flash").asBuildConfigValue()
        )
        buildConfigField(
            "String",
            "AI_INSIGHT_MODEL",
            localProperty("AI_INSIGHT_MODEL", localProperty("AI_MODEL", "qwen-plus")).asBuildConfigValue()
        )
        buildConfigField("String", "DASHSCOPE_API_KEY", localProperty("DASHSCOPE_API_KEY").asBuildConfigValue())
        buildConfigField("String", "DASHSCOPE_BASE_URL", localProperty("DASHSCOPE_BASE_URL").asBuildConfigValue())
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
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.androidx.navigation.ui.ktx)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.appcompat)
    implementation(libs.coroutines.android)
    implementation(libs.material)

    kapt(libs.androidx.room.compiler)

    testImplementation(libs.androidx.arch.core.testing)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
