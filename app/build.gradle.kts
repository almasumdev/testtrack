import java.util.Properties

plugins {
    // No kotlin-android: AGP 9 compiles Kotlin itself. The Compose compiler is still its own plugin.
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
    // Applied here too, not only at the root: the root's own apply only reaches its own build
    // scripts (hence "ktlintKotlinScriptCheck" and nothing else): the actual app/src Kotlin
    // needs the plugin on the module that holds it, which for this single-module project is
    // this one.
    alias(libs.plugins.ktlint)
}

// See the root build.gradle.kts for why this exists on both: the setting itself is per-project,
// so applying the plugin at the root does not carry this configuration down to this module.
ktlint {
    android.set(true)
}

/**
 * Config that must not be committed.
 *
 * Precedence is environment variable first so CI can inject without a file, then
 * `local.properties`, which is gitignored. Nothing here has a real default: a missing key
 * produces an empty string and a loud warning rather than a value that silently half-works.
 *
 * See local.properties.example for the keys.
 */
val localProperties =
    Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) file.inputStream().use { load(it) }
    }

fun secret(key: String): String {
    val value = System.getenv(key) ?: localProperties.getProperty(key)
    if (value.isNullOrBlank()) {
        logger.warn("WARNING: $key is not set. Add it to local.properties: see local.properties.example.")
        return ""
    }
    return value
}

/*
 * The live API, and the dev one debug talks to when it is configured.
 *
 * `TESTTRACK_DEV_API_BASE` (env var first, then local.properties) is the dev server's API root. It
 * is read quietly: unlike the secrets above, a blank value is a normal setup and means "use live".
 * `-PprodApi` forces live even when the key is set, for the odd debug run that needs real data.
 * The dev URL itself is never written into the repo.
 */
val liveApiBase = "https://testtrack.eazyverse.com/api/v1"
val devApiBase: String =
    (System.getenv("TESTTRACK_DEV_API_BASE") ?: localProperties.getProperty("TESTTRACK_DEV_API_BASE"))
        ?.trim()
        .orEmpty()
val debugUsesDev = devApiBase.isNotEmpty() && !providers.gradleProperty("prodApi").isPresent

android {
    namespace = "com.eazyverse.testtrack"
    compileSdk = 37

    defaultConfig {
        // The id Play knows. The debug build appends `.debug` to it and is a separate app on the
        // phone with its own Firebase registration; see the debug block below.
        applicationId = "com.eazyverse.testtrack"
        minSdk = 26
        targetSdk = 37
        versionCode = 116
        versionName = "2.8.6"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "WEB_CLIENT_ID", "\"${secret("TESTTRACK_WEB_CLIENT_ID")}\"")
        buildConfigField("String", "GROUP_URL", "\"${secret("TESTTRACK_GROUP_URL")}\"")

        /*
         * Where our own API lives. A field rather than a constant, because debug and release
         * point at different places and a constant is a thing somebody has to remember to
         * change back before shipping.
         *
         * Overridden per build type below. This default is the live one, so a build type that
         * forgets to set it talks to production rather than to nothing.
         */
        buildConfigField("String", "API_BASE", "\"$liveApiBase\"")
    }

    /**
     * Release signing, if a keystore is configured. Skipped otherwise so a fresh clone still
     * builds debug without any setup. Google sign-in is bound to the signing certificate, so a
     * release build needs its SHA-1 registered in the Cloud console or sign-in fails at runtime.
     */
    val storePath = System.getenv("TESTTRACK_KEYSTORE") ?: localProperties.getProperty("TESTTRACK_KEYSTORE")
    signingConfigs {
        if (!storePath.isNullOrBlank() && file(storePath).exists()) {
            create("release") {
                storeFile = file(storePath)
                storePassword = System.getenv("TESTTRACK_KEYSTORE_PASSWORD")
                    ?: localProperties.getProperty("TESTTRACK_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("TESTTRACK_KEY_ALIAS")
                    ?: localProperties.getProperty("TESTTRACK_KEY_ALIAS")
                keyPassword = System.getenv("TESTTRACK_KEY_PASSWORD")
                    ?: localProperties.getProperty("TESTTRACK_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Always the live API, whatever local.properties says. Set here rather than inherited.
            buildConfigField("String", "API_BASE", "\"$liveApiBase\"")
            manifestPlaceholders["crashlytics"] = "true"
            manifestPlaceholders["analytics"] = "true"
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }

        /**
         * Its own app on the phone, beside the release build rather than on top of it.
         *
         * The two used to share an id, and sharing one meant that installing what was being worked
         * on replaced what was being tested. On a phone that is also a tester's phone that is the
         * wrong trade: the release build is the one in the cohort, owing days to twelve other
         * people, and it should not go anywhere because somebody wanted to look at a screen.
         *
         * The suffix is what separates them, and it is not free. An application id is the primary
         * key for Firebase, for Google sign-in and for Play, so `com.eazyverse.testtrack.debug`
         * needs its own Android app in the Firebase project with its own signing SHA-1s
         * registered, or sign-in comes back refused with nothing wrong in the code. That
         * registration exists; `app/google-services.json` carries the client for it.
         *
         * Play's own in-app update check has no such app, and says so rather than failing: see
         * AppUpdateService, which treats a sideloaded install as "no update, no block".
         */
        debug {
            applicationIdSuffix = ".debug"
            /*
             * Said on the version line, so a screenshot of a debug build is never taken for a
             * release, and so it says which server it is talking to: "-dev" is the dev server,
             * "-debug-live" is a debug build on real data.
             */
            versionNameSuffix = if (debugUsesDev) "-dev" else "-debug-live"

            /*
             * The dev server when TESTTRACK_DEV_API_BASE is set (still HTTPS, so no cleartext
             * exemption is needed), the live API otherwise or with `-PprodApi`.
             *
             * Set explicitly rather than inherited, so that pointing debug somewhere else touches
             * nothing that ships.
             */
            buildConfigField("String", "API_BASE", "\"${if (debugUsesDev) devApiBase else liveApiBase}\"")

            /*
             * Signed with the release key where there is one, and it is no longer load-bearing.
             *
             * It was: with one shared id, two different keys meant a debug build could not be
             * installed over a release one without an uninstall, and an uninstall costs the
             * signed-in session and the usage access that had to be argued out
             * of Samsung's restricted settings. The suffix settles that by keeping the two apart
             * altogether.
             *
             * Kept because both keys are registered against the debug package either way, and
             * because one key across every build this machine makes is one fewer thing that can
             * refuse an `install -r` for a reason nobody remembers. Falls back to the ordinary
             * debug key where the keystore is absent, so a fresh checkout still builds.
             */
            signingConfig = signingConfigs.findByName("release") ?: signingConfig

            /*
             * No crash reports and no analytics off this machine.
             *
             * Every build here is a debug build, and a debug build spends its life being force
             * stopped, reinstalled over, and crashed on purpose. Left on, it would fill the very
             * dashboard that exists to show what is happening to testers with what is happening
             * to me.
             */
            manifestPlaceholders["crashlytics"] = "false"
            manifestPlaceholders["analytics"] = "false"
        }
    }

    // No kotlinOptions block: AGP 9 removed it, and built-in Kotlin takes its jvmTarget from
    // targetCompatibility below, so the two can no longer drift apart.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    // Only the app's own languages, here and in every library. The list is res/values/languages.xml.
    // These are resource folder names: "in" is Indonesian ("id" would drop it), and "pt-rBR" keeps
    // our values-pt as well as the libraries' Brazilian words.
    androidResources {
        localeFilters += listOf("en", "ko", "vi", "ja", "ar", "tr", "pt-rBR", "in", "es", "fr", "ru", "bn")
    }

    // Every language in every install, so one chosen in the app is there on a phone that never had it.
    bundle {
        language {
            enableSplit = false
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Robolectric reads the merged resources (Barlow, the theme), for the video frames below.
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

/*
 * The videos' frames: the app's real screens drawn by Robolectric, on the JVM, with no
 * device. Off unless asked for, so testDebugUnitTest stays fast; the class reports itself skipped.
 *
 *     ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*VideoFrames*"
 */
val videoFrames = providers.gradleProperty("videoFrames").isPresent
tasks.withType<Test>().configureEach {
    if (videoFrames) {
        systemProperty("videoFrames", "true")
        // Each video's frames in their own folder under this one (Frame's [video]).
        systemProperty("videoFrames.out", rootProject.file("media/public/frames").absolutePath)
        systemProperty("videoFrames.art", rootProject.file("store/art").absolutePath)
        // The frames are the output, and they are wanted again on every run.
        outputs.upToDateWhen { false }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    /*
     * Icons, in place of material-icons-extended.
     *
     * Material's own set is frozen legacy, and Google's guidance is not to ship the extended
     * artifact at all: two thousand icons behind one import, for the thirty this app draws.
     * Lucide is one uniform 24px grid at a 2px stroke, which is the half of the redesign an icon
     * set is responsible for, and it holds up beside a monospace numeral in a way Material's
     * mixed filled-and-outlined set never did.
     *
     * Same shape of artifact, so the same R8 shrinking applies: `Lucide.Check` is a top level
     * extension property, and the ones nothing references do not reach the release build.
     */
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.lucide)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.ui.tooling)

    // Identity: the Google ID token the membership service verifies.
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    // Authorization client: only to hand back the Drive access older builds asked for (OldDriveGrant).
    implementation(libs.play.services.auth)

    implementation(platform(libs.firebase.bom))
    // Sign-in: the Google account becomes a Firebase session, whose token our server accepts.
    implementation(libs.firebase.auth)
    // Firestore for one thing only now: the in-app update gate's config/app document, written at
    // release time. Everything else the app shows comes from our own server.
    implementation(libs.firebase.firestore)
    // Push from our server.
    implementation(libs.firebase.messaging)
    // Crash reports and the handful of automatic events. Both are opt-out for the tester through
    // Play, and neither is given anything about who they are beyond what Firebase collects itself.
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    // The rating ask's limits, tunable without a release; defaults are compiled in.
    implementation(libs.firebase.config)

    // Play's in-app update flow. It answers whether *this* install can update right now, which is
    // a question only Play can answer: it knows the track the copy came from and the rollout it
    // sits in.
    implementation(libs.play.app.update)
    // Play's own rating card, asked for after a value moment.
    implementation(libs.play.review)
    // Play's install referrer, read once so a friend's invite code reaches the first sign-in.
    implementation(libs.install.referrer)
    // Task.await(), which the update service is written against. The rest of this app hand-rolls
    // it with suspendCancellableCoroutine; this one file is kept identical to the original.
    implementation(libs.coroutines.play.services)

    implementation(libs.coil.compose)

    // The half-hourly feedback check, kept as the backstop for push. See data/FeedbackWatch.
    implementation(libs.androidx.work.runtime)

    testImplementation(libs.junit)
    // Video frames only; see the videoFrames block above.
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    testImplementation(libs.androidx.espresso.core)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // The screens themselves, opened on a device. Everything else here checks what the app
    // computes; this is the only thing that checks what somebody is actually shown.
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    debugImplementation(libs.androidx.ui.test.manifest)
}

// Tokens.kt is the only source for component colours, including native Android surfaces.
val syncThemeColors =
    tasks.register<Exec>("syncThemeColors") {
        workingDir(rootProject.projectDir)
        commandLine("python", "scripts/sync_theme_colors.py")
        inputs.file("src/main/java/com/eazyverse/testtrack/ui/theme/Tokens.kt")
        inputs.file(rootProject.file("scripts/sync_theme_colors.py"))
        outputs.files("src/main/res/values/colors.xml", "src/main/res/values-night/colors.xml")
    }
val checkAppColors =
    tasks.register<Exec>("checkAppColors") {
        dependsOn(syncThemeColors)
        workingDir(rootProject.projectDir)
        commandLine("python", "scripts/check_app.py", "--colors-only")
    }
tasks.named("preBuild") { dependsOn(checkAppColors) }
