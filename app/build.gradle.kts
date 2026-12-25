import java.io.FileInputStream
import java.util.Properties
import org.gradle.api.GradleException

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// 专用 release 签名（2026-12-22 老板拍板 seq717/721）：只从 local.properties 的 ciyi.release.*
// 或环境变量 CIYI_RELEASE_* 读取；不入库、不打印；缺失时 release 构建显式失败，禁止静默回退 debug 签名。
val localProps = Properties()
val localPropsFile = rootProject.file("local.properties")
if (localPropsFile.isFile) {
    FileInputStream(localPropsFile).use { localProps.load(it) }
}

fun releaseSigningValue(envName: String, propName: String): String? =
    System.getenv(envName)?.takeIf { it.isNotBlank() }
        ?: localProps.getProperty(propName)?.takeIf { it.isNotBlank() }

val releaseStoreFile = releaseSigningValue("CIYI_RELEASE_STORE_FILE", "ciyi.release.storeFile")
val releaseStorePassword = releaseSigningValue("CIYI_RELEASE_STORE_PASSWORD", "ciyi.release.storePassword")
val releaseKeyAlias = releaseSigningValue("CIYI_RELEASE_KEY_ALIAS", "ciyi.release.keyAlias")
val releaseKeyPassword = releaseSigningValue("CIYI_RELEASE_KEY_PASSWORD", "ciyi.release.keyPassword")
val missingReleaseSigning = buildList {
    if (releaseStoreFile == null) add("CIYI_RELEASE_STORE_FILE / ciyi.release.storeFile")
    if (releaseStorePassword == null) add("CIYI_RELEASE_STORE_PASSWORD / ciyi.release.storePassword")
    if (releaseKeyAlias == null) add("CIYI_RELEASE_KEY_ALIAS / ciyi.release.keyAlias")
    if (releaseKeyPassword == null) add("CIYI_RELEASE_KEY_PASSWORD / ciyi.release.keyPassword")
}
val releaseSigningReady = missingReleaseSigning.isEmpty()

android {
    namespace = "com.ciyi.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.ciyi.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 91
        versionName = "1.29.1"
        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        if (releaseSigningReady) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = releaseStorePassword!!
                keyAlias = releaseKeyAlias!!
                keyPassword = releaseKeyPassword!!
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            if (releaseSigningReady) signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // 仅供 :benchmark 目标使用（WS3-3.1 Macrobenchmark）：量测要求非 debuggable，profileable 见 src/benchmark/AndroidManifest.xml。
        // benchmark 变体维持 debug 签名（BM 工具链不受 release 证书切换影响）；不参与 assembleRelease。
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            matchingFallbacks += listOf("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

// release 构建（assemble/bundle/package/sign/validateSigning/install Release）缺签名配置时显式失败；
// debug/JVM 测试/benchmark 构建不读取 release 密钥，不受影响。
gradle.taskGraph.whenReady {
    val releaseRequested = allTasks.any { task ->
        task.project == project && (
            task.name == "assembleRelease" ||
                task.name == "bundleRelease" ||
                task.name == "validateSigningRelease" ||
                task.name.startsWith("packageRelease") ||
                task.name.startsWith("signRelease") ||
                task.name.startsWith("installRelease")
            )
    }
    if (releaseRequested && !releaseSigningReady) {
        throw GradleException(
            "缺少 release 签名配置：${missingReleaseSigning.joinToString("、")}；" +
                "请在 local.properties 设置 ciyi.release.storeFile/storePassword/keyAlias/keyPassword " +
                "或环境变量 CIYI_RELEASE_STORE_FILE/STORE_PASSWORD/KEY_ALIAS/KEY_PASSWORD（不得回退 debug 签名）"
        )
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation("androidx.compose.animation:animation")
    implementation(libs.androidx.activity.compose)
    // WS6/A：FileProvider 显式固定 androidx.core:core-ktx（既有 AndroidX，非第三方；原仅经 activity 传递）。
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.sqlite.jdbc)
}
