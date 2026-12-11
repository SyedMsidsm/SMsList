import com.android.build.api.artifact.SingleArtifact
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.smlist.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.smlist.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 13
        versionName = "1.0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }

    signingConfigs {
        create("release") {
            val storeFilePath = localProperties.getProperty("smlist.storeFile")
            if (!storeFilePath.isNullOrBlank()) {
                storeFile = file(storeFilePath)
                storePassword = localProperties.getProperty("smlist.storePassword")
                keyAlias = localProperties.getProperty("smlist.keyAlias")
                keyPassword = localProperties.getProperty("smlist.keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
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
        compose = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.biometric)
    ksp(libs.androidx.room.compiler)

    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
}

abstract class VerifyMergedManifestTask : DefaultTask() {
    @get:InputFile
    abstract val mergedManifest: RegularFileProperty

    @get:Input
    abstract val variantName: Property<String>

    @get:Input
    abstract val forbiddenPermissions: SetProperty<String>

    @TaskAction
    fun verify() {
        val file = mergedManifest.get().asFile
        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(file)

        val androidNs = "http://schemas.android.com/apk/res/android"
        val permissions = doc.getElementsByTagName("uses-permission")
        val forbidden = forbiddenPermissions.get()
        val foundForbidden = mutableListOf<String>()
        for (i in 0 until permissions.length) {
            val name = permissions.item(i).attributes?.getNamedItemNS(androidNs, "name")?.nodeValue
            if (name != null && name in forbidden) {
                foundForbidden += name
            }
        }
        if (foundForbidden.isNotEmpty()) {
            throw GradleException("S1 violation: forbidden permissions in ${variantName.get()} merged manifest: $foundForbidden")
        }

        val appNode = doc.getElementsByTagName("application").item(0)
            ?: throw GradleException("No <application> element in ${variantName.get()} merged manifest")
        val allowBackup = appNode.attributes?.getNamedItemNS(androidNs, "allowBackup")?.nodeValue
        if (allowBackup != "false") {
            throw GradleException("S2 violation: android:allowBackup must be false (was $allowBackup)")
        }
        val dataExtraction = appNode.attributes?.getNamedItemNS(androidNs, "dataExtractionRules")?.nodeValue
        if (dataExtraction.isNullOrBlank()) {
            throw GradleException("S2 violation: android:dataExtractionRules must be set")
        }
        val fullBackup = appNode.attributes?.getNamedItemNS(androidNs, "fullBackupContent")?.nodeValue
        if (fullBackup.isNullOrBlank()) {
            throw GradleException("S2 violation: android:fullBackupContent must be set")
        }
        val cleartext = appNode.attributes?.getNamedItemNS(androidNs, "usesCleartextTraffic")?.nodeValue
        if (cleartext != "false") {
            throw GradleException("S9 violation: android:usesCleartextTraffic must be false (was $cleartext)")
        }
        if (variantName.get().equals("Release", ignoreCase = true)) {
            val debuggable = appNode.attributes?.getNamedItemNS(androidNs, "debuggable")?.nodeValue
            if (debuggable == "true") {
                throw GradleException("S9 violation: Release manifest must not be debuggable")
            }
        }

        // S3 check: only MainActivity (launcher) may be an exported app activity.
        val activities = doc.getElementsByTagName("activity")
        for (i in 0 until activities.length) {
            val node = activities.item(i)
            val name = node.attributes?.getNamedItemNS(androidNs, "name")?.nodeValue ?: continue
            val exported = node.attributes?.getNamedItemNS(androidNs, "exported")?.nodeValue
            if (name.startsWith("com.smlist.app.") && exported == "true" && name != "com.smlist.app.MainActivity") {
                throw GradleException("S3 violation: activity $name must have android:exported=\"false\"")
            }
        }

        // S3 check: only widget providers may be exported receivers; all alarm/action/restore receivers must be exported="false".
        val receivers = doc.getElementsByTagName("receiver")
        for (i in 0 until receivers.length) {
            val node = receivers.item(i)
            val name = node.attributes?.getNamedItemNS(androidNs, "name")?.nodeValue ?: continue
            val exported = node.attributes?.getNamedItemNS(androidNs, "exported")?.nodeValue
            val isAllowedWidgetProvider = name.startsWith("com.smlist.app.widget.") && name.endsWith("WidgetProvider")
            if (name.startsWith("com.smlist.app.") && exported == "true" && !isAllowedWidgetProvider) {
                throw GradleException("S3 violation: receiver $name must have android:exported=\"false\"")
            }
        }

        // S3 check: FileProvider and all providers must be exported="false".
        val providers = doc.getElementsByTagName("provider")
        for (i in 0 until providers.length) {
            val node = providers.item(i)
            val name = node.attributes?.getNamedItemNS(androidNs, "name")?.nodeValue ?: continue
            val exported = node.attributes?.getNamedItemNS(androidNs, "exported")?.nodeValue
            if (exported == "true") {
                throw GradleException("S3 violation: provider $name must have android:exported=\"false\"")
            }
        }

        logger.lifecycle("Merged manifest security check passed for ${variantName.get()} (0 forbidden permissions, S1/S2/S3/S9 verified).")
    }
}

androidComponents {
    onVariants { variant ->
        val capName = variant.name.replaceFirstChar { it.uppercase() }
        val verifyTask = tasks.register<VerifyMergedManifestTask>("verifyMergedManifest$capName") {
            group = "verification"
            description = "Verifies S1, S2, and S9 on $capName merged manifest."
            mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            variantName.set(capName)
            forbiddenPermissions.set(
                setOf(
                    "android.permission.INTERNET",
                    "android.permission.ACCESS_NETWORK_STATE",
                    "android.permission.READ_SMS",
                    "android.permission.SEND_SMS",
                    "android.permission.RECEIVE_SMS",
                    "android.permission.READ_CONTACTS",
                    "android.permission.WRITE_CONTACTS",
                    "android.permission.ACCESS_FINE_LOCATION",
                    "android.permission.ACCESS_COARSE_LOCATION",
                    "android.permission.RECORD_AUDIO",
                ),
            )
        }

        tasks.matching { it.name == "assemble$capName" || it.name == "check" }.configureEach {
            dependsOn(verifyTask)
        }
    }
}
