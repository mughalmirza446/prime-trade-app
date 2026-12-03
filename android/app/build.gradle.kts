import java.awt.Color as AwtColor
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.net.URL
import java.security.MessageDigest
import javax.imageio.ImageIO

plugins {
    id("com.android.application")
}

android {
    namespace = "com.primetrade.official"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.primetrade.official"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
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

    packaging {
        resources {
            excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
        }
    }
}

// Fetch the same full official logo used by the live PRIME TRADE V40 site.
// The pinned hash stops an unexpected replacement from entering the APK.
val prepareOfficialBrandAssets = tasks.register("prepareOfficialBrandAssets") {
    val logoFile = layout.projectDirectory.file("src/main/res/drawable-nodpi/prime_trade_original_logo.jpg").asFile
    val foregroundFile = layout.projectDirectory.file("src/main/res/drawable-nodpi/ic_launcher_foreground.png").asFile
    val densitySizes = mapOf("mdpi" to 48, "hdpi" to 72, "xhdpi" to 96, "xxhdpi" to 144, "xxxhdpi" to 192)
    outputs.files(logoFile, foregroundFile)
    densitySizes.keys.forEach { density ->
        outputs.file(layout.projectDirectory.file("src/main/res/mipmap-$density/ic_launcher.png"))
        outputs.file(layout.projectDirectory.file("src/main/res/mipmap-$density/ic_launcher_round.png"))
    }
    outputs.upToDateWhen { false }

    doLast {
        val url = "https://prime-trade-v14.hatchable.site/prime-trade-original.jpg"
        val expectedSha256 = "ca2dd2a34665e3004bd83273fdf7e00b9ab73279b6d63350fb5d64f16402ea32"
        val bytes = URL(url).openConnection().apply {
            connectTimeout = 15000
            readTimeout = 20000
        }.getInputStream().use { it.readBytes() }
        val actualSha256 = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        check(actualSha256 == expectedSha256) {
            "Official PRIME TRADE logo checksum mismatch; refusing to build with an unverified logo."
        }

        logoFile.parentFile.mkdirs()
        logoFile.writeBytes(bytes)
        val logo = ImageIO.read(logoFile) ?: error("Official PRIME TRADE logo could not be decoded.")

        val foreground = BufferedImage(432, 432, BufferedImage.TYPE_INT_ARGB)
        val foregroundGraphics = foreground.createGraphics()
        foregroundGraphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        val safeSide = 270
        foregroundGraphics.drawImage(logo, (432 - safeSide) / 2, (432 - safeSide) / 2, safeSide, safeSide, null)
        foregroundGraphics.dispose()
        foregroundFile.parentFile.mkdirs()
        ImageIO.write(foreground, "png", foregroundFile)

        densitySizes.forEach { (density, size) ->
            val folder = layout.projectDirectory.dir("src/main/res/mipmap-$density").asFile
            folder.mkdirs()
            val canvas = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
            val g = canvas.createGraphics()
            g.color = AwtColor(11, 31, 52)
            g.fillRect(0, 0, size, size)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            val margin = (size * 0.09f).toInt()
            g.drawImage(logo, margin, margin, size - (2 * margin), size - (2 * margin), null)
            g.dispose()
            ImageIO.write(canvas, "png", folder.resolve("ic_launcher.png"))
            ImageIO.write(canvas, "png", folder.resolve("ic_launcher_round.png"))
        }
        println("Verified and packaged the original PRIME TRADE logo ($actualSha256).")
    }
}

tasks.named("preBuild").configure {
    dependsOn(prepareOfficialBrandAssets)
}
