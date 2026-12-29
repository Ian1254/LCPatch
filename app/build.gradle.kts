import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.android.compose.screenshot")
}

val versionProperties = Properties().apply {
    rootProject.file("version.properties").inputStream().use(::load)
}
val appVersionCode = versionProperties.getProperty("VERSION_CODE")?.toIntOrNull()
    ?: error("VERSION_CODE is missing or invalid in version.properties")
val appVersionName = versionProperties.getProperty("VERSION_NAME")?.takeIf { it.isNotBlank() }
    ?: error("VERSION_NAME is missing in version.properties")

val discordId = providers.environmentVariable("LCPATCH_DISCORD_APPLICATION_ID").orNull.orEmpty()
val discordSdk = providers.environmentVariable("LCPATCH_DISCORD_SDK_DIR").orNull?.let { file(it) }
val discordAar = discordSdk?.resolve("lib/release/discord_partner_sdk.aar")
if (discordSdk != null || discordId.isNotEmpty()) {
    require(discordId.matches(Regex("[1-9][0-9]{15,18}")) && discordId.toLongOrNull() != null)
    require(discordAar?.isFile == true && discordSdk?.resolve("include/discordpp.h")?.isFile == true) {
        "Missing Discord Social SDK Android AAR or C++ headers"
    }
}

android {
    experimentalProperties["android.experimental.enableScreenshotTest"] = true
    // Reuse the PC supplement fixtures for unit and Compose screenshot tests.
    sourceSets.configureEach {
        if (name == "screenshotTest") kotlin.srcDir("src/test/java/com/filepermwebui")
    }
    namespace = "com.lcpatch"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "com.lcpatch"
        manifestPlaceholders["appLabel"] = "@string/app_name"
        minSdk = 28
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = appVersionCode
        versionName = appVersionName
        ndk { abiFilters += "arm64-v8a" }
        buildConfigField("long", "DISCORD_APPLICATION_ID", "${discordId.ifEmpty { "0" }}L")
        discordSdk?.let { sdk ->
            externalNativeBuild {
                cmake {
                    arguments += listOf("-DANDROID_STL=c++_shared", "-DDISCORD_HEADERS=${sdk.resolve("include").absolutePath}")
                }
            }
        }
    }

    if (discordSdk != null) externalNativeBuild {
        cmake { path = file("src/discord/CMakeLists.txt") }
    }
    buildFeatures {
        prefab = discordSdk != null
        aidl = true
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        jniLibs { useLegacyPackaging = true }
        resources { excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*") }
    }
    buildTypes {
        debug {
            if (providers.gradleProperty("preview").orNull.toBoolean()) {
                applicationIdSuffix = ".preview"
                manifestPlaceholders["appLabel"] = "LCPatch Preview"
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
}

dependencies {
    if (discordAar != null) {
        implementation(files(discordAar))
        implementation("androidx.browser:browser:1.8.0")
    }
    // Stellar's official compatibility layer implements this protocol. This is
    // the client SDK only: installing Shizuku Manager is not required.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("androidx.activity:activity-compose:1.12.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.documentfile:documentfile:1.1.0")
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    screenshotTestImplementation(composeBom)
    val miuix = "0.9.5-rc07"
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:$miuix")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:$miuix")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:$miuix")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:$miuix")
    implementation("top.yukonga.miuix.kmp:miuix-material-android:$miuix")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:$miuix")
    implementation("dev.chrisbanes.haze:haze:2.1.0")
    implementation("dev.chrisbanes.haze:haze-blur:2.1.0")
    implementation("com.github.houbb:opencc4j:1.14.0")
    implementation("org.tukaani:xz:1.10")
    implementation("at.yawk.lz4:lz4-java:1.10.3")
    implementation("androidx.compose.material:material-icons-core")
    compileOnly("io.github.libxposed:api:102.0.0")
    implementation("io.github.libxposed:service:102.0.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.json:json:20240303")
    testImplementation("com.android.tools.screenshot:screenshot-validation-api:0.0.1-alpha16")
    testImplementation("androidx.compose.ui:ui-tooling")
    screenshotTestImplementation("com.android.tools.screenshot:screenshot-validation-api:0.0.1-alpha16")
    screenshotTestImplementation("androidx.compose.ui:ui-tooling")
    screenshotTestImplementation("junit:junit:4.13.2")
    screenshotTestImplementation("org.json:json:20240303")
}
