import java.awt.Color as AwtColor
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.security.MessageDigest
import java.net.URL
import javax.imageio.ImageIO

plugins {
    id("com.android.application")
}

val releaseKeyStorePath = providers.environmentVariable("PT_RELEASE_KEYSTORE_PATH").orNull
val releaseStorePassword = providers.environmentVariable("PT_RELEASE_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("PT_RELEASE_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("PT_RELEASE_KEY_PASSWORD").orNull
val stableReleaseSigningConfigured = !releaseKeyStorePath.isNullOrBlank()
        && !releaseStorePassword.isNullOrBlank()
        && !releaseKeyAlias.isNullOrBlank()
        && !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "com.primetrade.official"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.primetrade.official"
        minSdk = 24
        targetSdk = 36
        // Updates open the verified official release page; Android retains final install confirmation.
        // Native Online Arena board layout heights are converted to px after dp-based sizing.
        // Microphone permission is used only for foreground Messenger voice notes.
        versionCode = 181
        versionName = "1.13.77"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["ptAdmobAppId"] = "ca-app-pub-3940256099942544~3347511713"
        buildConfigField("boolean", "PT_ADS_ENABLED", "false")
        buildConfigField("String", "PT_ADS_APP_ID", "\"\"")
        buildConfigField("String", "PT_REWARDED_AD_UNIT_ID", "\"\"")
        buildConfigField("String", "PT_SNAKE_AD_UNIT_ID", "\"\"")
    }
    flavorDimensions += "distribution"
    productFlavors {
        create("sideload") {
            dimension = "distribution"
            buildConfigField("boolean", "PT_PLAY_STORE_DISTRIBUTION", "false")
        }
        create("playStore") {
            dimension = "distribution"
            buildConfigField("boolean", "PT_PLAY_STORE_DISTRIBUTION", "true")
        }
    }
    signingConfigs {
        create("stableRelease") {
            if (stableReleaseSigningConfigured) {
                storeFile = file(releaseKeyStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".v162"
            versionNameSuffix = "-test"
            // Google sample App ID + Next-Gen sample interstitial. Test inventory only; no earnings.
            manifestPlaceholders["ptAdmobAppId"] = "ca-app-pub-3940256099942544~3347511713"
            buildConfigField("boolean", "PT_ADS_ENABLED", "true")
            buildConfigField("String", "PT_ADS_APP_ID", "\"ca-app-pub-3940256099942544~3347511713\"")
            buildConfigField("String", "PT_REWARDED_AD_UNIT_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
            buildConfigField("String", "PT_SNAKE_AD_UNIT_ID", "\"ca-app-pub-3940256099942544/1033173712\"")
        }
        release {
            if (stableReleaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("stableRelease")
            }
            isDebuggable = false
            isMinifyEnabled = false
            val ownerAdMobAppId = providers.gradleProperty("PT_ADMOB_APP_ID")
                .orElse(providers.environmentVariable("PT_ADMOB_APP_ID")).orElse("").get()
            val ownerGameInterstitialId = providers.gradleProperty("PT_GAME_INTERSTITIAL_AD_UNIT_ID")
                .orElse(providers.environmentVariable("PT_GAME_INTERSTITIAL_AD_UNIT_ID"))
                .orElse(providers.gradleProperty("PT_SNAKE_AD_UNIT_ID"))
                .orElse(providers.environmentVariable("PT_SNAKE_AD_UNIT_ID")).orElse("").get()
            val ownerRewardedId = providers.gradleProperty("PT_REWARDED_AD_UNIT_ID")
                .orElse(providers.environmentVariable("PT_REWARDED_AD_UNIT_ID")).orElse("").get()
            val validAppId = Regex("ca-app-pub-[0-9]{16}~[0-9]{10}").matches(ownerAdMobAppId)
            val adUnitPattern = Regex("ca-app-pub-[0-9]{16}/[0-9]{10}")
            val validAdUnit = adUnitPattern.matches(ownerGameInterstitialId)
            val validRewardedId = adUnitPattern.matches(ownerRewardedId)
            val liveAdsConfigured = validAppId && validAdUnit
            manifestPlaceholders["ptAdmobAppId"] = if (validAppId) ownerAdMobAppId else ""
            buildConfigField("boolean", "PT_ADS_ENABLED", liveAdsConfigured.toString())
            buildConfigField("String", "PT_ADS_APP_ID", "\""+(if (validAppId) ownerAdMobAppId else "")+"\"")
            buildConfigField("String", "PT_SNAKE_AD_UNIT_ID", "\""+(if (validAdUnit) ownerGameInterstitialId else "")+"\"")
            buildConfigField("String", "PT_REWARDED_AD_UNIT_ID", "\""+(if (validRewardedId) ownerRewardedId else "")+"\"")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures {
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        resources {
            excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
        }
    }
}

// Avoid duplicate classes if any transitive dependency introduces legacy Ads artifacts.
configurations.configureEach {
    exclude(group = "com.google.android.gms", module = "play-services-ads")
    exclude(group = "com.google.android.gms", module = "play-services-ads-lite")
}

dependencyLocking {
    lockAllConfigurations()
}

// Both the in-app brand bar and every launcher density use the verified original PRIME TRADE logo.
// Only uniform resizing and Android safe-zone placement are applied: no redraw or recolouring.
val prepareOfficialBrandAssets = tasks.register("prepareOfficialBrandAssets") {
    val sourceLogoFile = layout.projectDirectory.file("src/main/assets/prime_trade_original_logo.jpg").asFile
    val officialStampFile = layout.projectDirectory.file("src/main/assets/prime-trade-premium-round-stamp.png").asFile
    val officialStampUrl = "https://prime-trade-v14.hatchable.site/prime-trade-premium-round-stamp.png"
    val expectedStampSha256 = "8cf5bdaed05fd7605c558ba448cf7f734e2731866c72764c7eff82a615daa0f4"
    val logoFile = layout.projectDirectory.file("src/main/res/drawable-nodpi/prime_trade_original_logo.jpg").asFile
    val foregroundFile = layout.projectDirectory.file("src/main/res/drawable-nodpi/ic_launcher_foreground.png").asFile
    val densitySizes = mapOf("mdpi" to 48, "hdpi" to 72, "xhdpi" to 96, "xxhdpi" to 144, "xxxhdpi" to 192)
    inputs.file(sourceLogoFile)
    inputs.property("officialStampUrl", officialStampUrl)
    inputs.property("expectedStampSha256", expectedStampSha256)
    outputs.files(logoFile, foregroundFile, officialStampFile)
    densitySizes.keys.forEach { density ->
        outputs.file(layout.projectDirectory.file("src/main/res/mipmap-$density/ic_launcher.png"))
        outputs.file(layout.projectDirectory.file("src/main/res/mipmap-$density/ic_launcher_round.png"))
    }
    outputs.upToDateWhen { false }

    doLast {
        check(sourceLogoFile.isFile) {
            "The committed original PRIME TRADE logo asset is missing; refusing to generate replacement branding."
        }
        val expectedSha256 = "ca2dd2a34665e3004bd83273fdf7e00b9ab73279b6d63350fb5d64f16402ea32"
        val bytes = sourceLogoFile.readBytes()
        val actualSha256 = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        check(actualSha256 == expectedSha256) {
            "Official PRIME TRADE logo checksum mismatch; refusing to build with an unverified logo."
        }
        // Fetch the one canonical round seal exported by the Official Web App.
        // The asset is identical in web, Owner Control and Android; the checksum prevents drift.
        officialStampFile.parentFile.mkdirs()
        val stampConnection = URL(officialStampUrl).openConnection().apply {
            connectTimeout = 15000
            readTimeout = 30000
        }
        stampConnection.getInputStream().use { input ->
            officialStampFile.outputStream().use { output -> input.copyTo(output) }
        }
        check(officialStampFile.isFile && officialStampFile.length() > 0L) {
            "The canonical PRIME TRADE premium round seal could not be downloaded."
        }
        val stampBytes = officialStampFile.readBytes()
        val stampSha256 = MessageDigest.getInstance("SHA-256").digest(stampBytes)
            .joinToString("") { "%02x".format(it) }
        check(stampSha256 == expectedStampSha256) {
            "Premium PRIME TRADE round seal checksum mismatch; all three platforms must use the same central-emblem artwork."
        }
        val stampImage = ImageIO.read(officialStampFile)
            ?: error("The official PRIME TRADE round seal PNG could not be decoded.")
        check(stampImage.width >= 600 && stampImage.height == stampImage.width && stampImage.colorModel.hasAlpha()) {
            "The official PRIME TRADE round seal must be a high-resolution square PNG with transparent outer background."
        }

        logoFile.parentFile.mkdirs()
        logoFile.writeBytes(bytes)
        val logo = ImageIO.read(logoFile) ?: error("Official PRIME TRADE logo could not be decoded.")

        // 72% of the adaptive canvas keeps the complete shield, PRIME TRADE wordmark and tagline
        // safely visible inside Android's round/squircle launcher masks.
        val foreground = BufferedImage(432, 432, BufferedImage.TYPE_INT_ARGB)
        val foregroundGraphics = foreground.createGraphics()
        foregroundGraphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        val safeSide = 312
        foregroundGraphics.drawImage(logo, (432 - safeSide) / 2, (432 - safeSide) / 2, safeSide, safeSide, null)
        foregroundGraphics.dispose()
        foregroundFile.parentFile.mkdirs()
        ImageIO.write(foreground, "png", foregroundFile)

        // Legacy launcher icons use the full original image edge-to-edge; remove the former 9% inset.
        densitySizes.forEach { (density, size) ->
            val folder = layout.projectDirectory.dir("src/main/res/mipmap-$density").asFile
            folder.mkdirs()
            val canvas = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
            val g = canvas.createGraphics()
            g.color = AwtColor(11, 31, 52)
            g.fillRect(0, 0, size, size)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.drawImage(logo, 0, 0, size, size, null)
            g.dispose()
            ImageIO.write(canvas, "png", folder.resolve("ic_launcher.png"))
            ImageIO.write(canvas, "png", folder.resolve("ic_launcher_round.png"))
        }
        println("Verified original PRIME TRADE logo ($actualSha256) and canonical premium round seal ($stampSha256); generated full-size launcher icons with 72% adaptive safe-zone scale.")
    }
}

tasks.named("preBuild").configure {
    dependsOn(prepareOfficialBrandAssets)
}


dependencies {
    // The current AGP Android Lint host tool graph brings these libraries in transitively.
    // Keep the build-only androidLintTool configuration on patched, mutually compatible releases.
    constraints {
        // Runtime dependency fixes for GMA Next-Gen's Android transitive graph.
        add("implementation", "com.google.guava:guava:33.7.2-android") {
            because("Fixes GHSA-xxph-c9ww-hj94 in the runtime Android variant")
        }
        add("implementation", "com.squareup.okio:okio:3.4.0") {
            because("Fixes GHSA-w33c-445m-f8w7 in the Okio multiplatform artifact")
        }
        add("implementation", "com.squareup.okio:okio-jvm:3.4.0") {
            because("Fixes GHSA-w33c-445m-f8w7 in the Okio JVM artifact")
        }
        add("androidLintTool", "com.google.guava:guava:33.7.2-jre") {
            because("Fixes GHSA-xxph-c9ww-hj94: unbounded allocation during deserialization")
        }
        add("androidLintTool", "org.apache.commons:commons-lang3:3.22.0") {
            because("Fixes GHSA-j288-q9x7-2f5v: uncontrolled recursion")
        }
        add("androidLintTool", "org.apache.httpcomponents:httpclient:4.5.14") {
            because("Includes the fix for GHSA-7r82-7xv7-xcpj; use the latest 4.5.x maintenance release")
        }
        add("androidLintTool", "org.apache.httpcomponents:httpmime:4.5.14") {
            because("Keep the HttpClient MIME companion aligned to the patched HttpClient release")
        }
        add("androidLintTool", "org.bouncycastle:bcpkix-jdk18on:1.87") {
            because("Use the latest Bouncy Castle PKIX release including security fixes")
        }
        add("androidLintTool", "org.bouncycastle:bcprov-jdk18on:1.87") {
            because("Fixes GHSA-9pwp-9qqc-pr26 and GHSA-qp49-qgx5-5m26")
        }
        add("androidLintTool", "org.bouncycastle:bcutil-jdk18on:1.87") {
            because("Keep Bouncy Castle PKIX, utility, and provider modules on one release")
        }
    }

    testImplementation("junit:junit:4.13.2")

    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.work:work-runtime:2.10.1")
    implementation("androidx.webkit:webkit:1.18.0")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

    // Preferred Google Mobile Ads Next-Gen SDK and UMP consent management.
    implementation("com.google.android.libraries.ads.mobile.sdk:ads-mobile-sdk:1.7.0")
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")

    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
