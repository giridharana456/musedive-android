import com.android.build.api.artifact.SingleArtifact
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "gg.neighbor.musedive"
    compileSdk = 36

    defaultConfig {
        applicationId = "gg.neighbor.musedive"
        // 26: notification channels, startForegroundService and continued gestures (DESIGN.md "SDK levels").
        minSdk = 26
        targetSdk = 36
        versionCode = 108
        versionName = "0.1.8"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            vcsInfo.include = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        // Robolectric screenshot tests need the merged resources.
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":avatar"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.camera.camera2)
    implementation(libs.camera.view)
    implementation(libs.camera.futures)
    implementation(libs.androidx.lifecycle.compose)
    implementation(libs.zxing.core)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
}

tasks.withType<Test>().configureEach {
    dependsOn(":avatar:buildHostPixel")
    inputs.files(rootProject.fileTree("avatar/build/host"))
    systemProperty("musedive.avatar.hostLibrary",
        rootProject.file("avatar/build/host/" + System.mapLibraryName("musepixel")).absolutePath)
}

// Inspect the actual APK with the installed Android SDK, including secondary dex files.
// R8's mapping can mention classes that no longer exist, so it is not evidence of executable code.
abstract class VerifyPairingApk : DefaultTask() {
    @get:InputDirectory abstract val apkDirectory: DirectoryProperty
    @get:InputFile abstract val dexDump: RegularFileProperty
    @get:InputFile abstract val aapt: RegularFileProperty

    @TaskAction fun verify() {
        val app = "gg.neighbor.musedive"
        val camera = "androidx.camera"
        val qr = "com.google.zxing.qrcode"
        val provider = "$camera.camera2.Camera2Config\$DefaultProvider"
        val context = "<init>(Landroid/content/Context;)V"
        val empty = "<init>()V"
        val required = mapOf(
            provider to setOf(empty, "getCameraXConfig"),
            "$camera.view.PreviewView" to setOf(context, "setController"),
            "$camera.view.LifecycleCameraController" to setOf(context, "bindToLifecycle"),
            "$camera.view.CameraController" to setOf(context, "setImageAnalysisAnalyzer"),
            "$qr.detector.Detector" to setOf("<init>", "detect"),
            "$qr.decoder.Decoder" to setOf(empty, "decode"),
            "$app.ui.QrCameraKt" to setOf("QrCamera", "scan"),
            "$app.ui.QrPairingKt" to setOf("PairingScreen", "ScanPairing"),
            "$app.ui.QrDecoder" to setOf(empty, "decode"),
            "$app.ui.WindowsFileButtonKt" to setOf("WindowsFileButton"),
            "$app.pairing.PairingImport" to setOf(empty, "importBytes"),
            "$app.core.pairing.PairingFile" to setOf(empty, "parse"),
            "$app.core.pairing.PairingCheck" to setOf(empty, "verify"),
            "$app.link.PairingStore" to setOf(context, "saveNew"),
            "$app.core.pairing.WindowsTransfer" to setOf(empty, "open"),
        )
        val apks = apkDirectory.asFileTree.matching { include("**/*.apk") }.files
        check(apks.isNotEmpty()) { "No release APK to inspect" }
        for (apk in apks) {
            val missing = required.mapValues { it.value.toMutableSet() }
            ZipFile(apk).use { zip ->
                for (entry in zip.entries()) {
                    if (!entry.name.matches(Regex("classes[0-9]*\\.dex"))) continue
                    val dex = temporaryDir.resolve(entry.name)
                    zip.getInputStream(entry).use { input -> dex.outputStream().use { input.copyTo(it) } }
                    val process = ProcessBuilder(dexDump.get().asFile.path, dex.path)
                        .redirectError(ProcessBuilder.Redirect.INHERIT).start()
                    process.inputStream.bufferedReader().useLines { lines ->
                        var wanted: MutableSet<String>? = null
                        var name = ""
                        var type = ""
                        var visible = false
                        for (line in lines) {
                            if (line.startsWith("  Class descriptor")) {
                                val klass = line.substringAfter("'L").substringBefore(";'").replace('/', '.')
                                wanted = missing[klass]
                                continue
                            }
                            val methods = wanted ?: continue
                            val field = line.trimStart()
                            when {
                                field.startsWith("name ") -> name = field.substringAfter("'").substringBefore("'")
                                field.startsWith("type ") -> type = field.substringAfter("'").substringBefore("'")
                                field.startsWith("access ") -> visible = "PUBLIC" in field
                                field.startsWith("code ") && field.endsWith("-") -> {
                                    // CameraX loads DefaultProvider reflectively. It must remain public.
                                    if (methods === missing[provider] && !visible) continue
                                    methods.remove(name)
                                    methods.remove(name + type)
                                }
                            }
                        }
                    }
                    check(process.waitFor() == 0) { "dexdump failed on ${entry.name}" }
                    dex.delete()
                }
            }
            val failures = missing.filterValues { it.isNotEmpty() }
            check(failures.isEmpty()) { "${apk.name} missing required pairing bytecode: $failures" }
            val dump = ProcessBuilder(aapt.get().asFile.path, "dump", "xmltree", apk.path, "AndroidManifest.xml")
                .redirectError(ProcessBuilder.Redirect.INHERIT).start()
            val manifest = dump.inputStream.bufferedReader().use { it.readText() }
            check(dump.waitFor() == 0 && provider in manifest && "android.permission.CAMERA" in manifest) {
                "${apk.name} missing camera permission or CameraX provider"
            }
            check("barcode_ui" !in manifest && "MlKitInitProvider" !in manifest) {
                "${apk.name} unexpectedly bundles a dynamic scanner"
            }
            logger.lifecycle("${apk.name} passed pairing DEX check (${required.size} classes)")
        }
    }
}

androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    val version = android.buildToolsVersion
    val suffix = if (System.getProperty("os.name").startsWith("Windows")) ".exe" else ""
    val tools = androidComponents.sdkComponents.sdkDirectory.map { it.dir("build-tools/$version") }
    val gate = tasks.register<VerifyPairingApk>("verifyReleasePairing") {
        apkDirectory.set(variant.artifacts.get(SingleArtifact.APK))
        dexDump.set(tools.map { it.file("dexdump$suffix") })
        aapt.set(tools.map { it.file("aapt$suffix") })
    }
    tasks.matching { it.name == "assembleRelease" }.configureEach { dependsOn(gate) }
}
