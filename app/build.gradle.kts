import com.android.tools.profgen.ArtProfileSerializer
import com.android.tools.profgen.extractProfileAsDm
import com.android.zipflinger.BytesSource
import com.android.zipflinger.ZipArchive
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.arafeh.crew"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.arafeh.crew"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "1.1.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
        }
        // The made-up PC in an app as fast as the released one, to measure it. Never published.
        create("bench") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    sourceSets.getByName("bench") {
        java.directories.add("src/debug/java")
        kotlin.directories.add("src/debug/java")
        res.directories.add("src/debug/res")
        manifest.srcFile("src/debug/AndroidManifest.xml")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    testImplementation(libs.json)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

/**
 * Newer Androids compile an app while it is installed when its profile is where they look for it. Without this a new version runs uncompiled,
 * and scrolls worse, until the phone was charged for a night. The Android plugin only adds the older kind, so this adds the other one to the finished file.
 */
object Profiles {
    fun add(apk: File, out: File) {
        val dm = ByteArrayOutputStream()
        extractProfileAsDm(apk, ArtProfileSerializer.V0_1_5_S, ArtProfileSerializer.METADATA_0_0_2, dm)
        val profile = ZipInputStream(dm.toByteArray().inputStream()).use { z -> generateSequence { z.nextEntry }.first { it.name == "primary.prof" }; z.readBytes() }
        if (apk != out) apk.copyTo(out, overwrite = true)
        ZipArchive(out.toPath()).use { it.add(BytesSource(profile, "assets/art-profile/baseline.prof", 0)) }
    }
}
// The released app gets it in its own file, before the store's tool aligns and signs that: nothing else to run.
tasks.matching { it.name == "packageRelease" }.configureEach {
    val from = layout.buildDirectory.dir("outputs/apk/release")
    doLast { val apk = from.get().asFile.listFiles()!!.single { it.extension == "apk" }; Profiles.add(apk, apk) }
}
// The one to measure with is signed already, so it gets it in a copy that is signed again.
tasks.register("readyBench") {
    val from = layout.buildDirectory.dir("outputs/apk/bench"); val to = layout.buildDirectory.file("outputs/ready/bench.apk")
    dependsOn("assembleBench"); inputs.dir(from); outputs.file(to)
    doLast { Profiles.add(from.get().asFile.listFiles()!!.single { it.extension == "apk" }, to.get().asFile) }
}
