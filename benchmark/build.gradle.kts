plugins {
    alias(libs.plugins.android.test)
}

android {
    namespace = "com.ciyi.app.benchmark"
    compileSdk = 37

    // AGP 9.4 只从模块 DSL 读取 self-instrumenting（不读根 gradle.properties）；
    // 生效后 test APK 合并清单 instrumentation targetPackage=com.ciyi.app.benchmark。
    experimentalProperties["android.experimental.self-instrumenting"] = true

    defaultConfig {
        minSdk = 26
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // 仅抑制模拟器运行报错项（其余 benchmark 自检保留，不得追加 DEBUGABLE/UNLOCKED 等）。
        testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR"
    }

    buildTypes {
        create("benchmark") {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    targetProjectPath = ":app"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.androidx.benchmark.macro.junit4)
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.runner)
    implementation(libs.androidx.test.uiautomator)
}
