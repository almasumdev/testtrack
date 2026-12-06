package com.eazyverse.testtrack.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * What we can learn about another tester's app, and how to open it.
 *
 * Reaches packages with a launcher activity and no others, which is what the `<queries>` block in
 * the manifest asks for. Every app in a cohort has one, so this is no narrower in practice than
 * QUERY_ALL_PACKAGES was, and unlike that permission it does not cost us Play.
 *
 * So NameNotFoundException now means "not installed, or has no launcher entry" rather than plainly
 * "not installed". The ambiguity is theoretical: an app with no launcher entry cannot be opened by
 * a round either, so it never reaches a cohort to be asked about.
 */
object InstalledApps {
    data class Info(
        val installed: Boolean,
        /** When it was first installed. Survives updates, resets on uninstall, so it *is* the streak. */
        val firstInstall: Long = 0L,
        /**
         * `com.android.vending` means it came from Play rather than a sideload.
         *
         * A closed-test build can only be installed from Play by someone
         * already opted in, so the source is the one thing on the device that says the tester
         * opted in at all, and opting in is the only thing Play counts. A sideloaded copy passed
         * around the group would otherwise pass every check here and still be worth nothing.
         */
        val installer: String? = null,
        val label: String? = null,
        /** From the same [android.content.pm.PackageInfo] read as everything else here: no extra cost. */
        val versionCode: Long = 0L,
        val versionName: String? = null,
    ) {
        val fromPlay: Boolean get() = installed && installer == "com.android.vending"
    }

    /**
     * Cached because a list of fourteen rows asks for this on every recomposition.
     *
     * The cache used to be justified by "an install lands as a fresh process anyway", which is
     * true of installing *this* app and not of installing any other. TestTrack sits in the
     * background the whole time the tester is in Play, so it comes back to the same process
     * holding the same answer it cached before they left: not installed. Hence [refresh].
     */
    private val infoCache = ConcurrentHashMap<String, Info>()

    /**
     * Bumped whenever a cached answer actually changes.
     *
     * Compose state rather than a plain counter, so that reading it is a subscription. Clearing a
     * map cannot make anything recompose on its own: a screen that never re-reads is exactly as
     * stale as a cache that was never cleared.
     */
    private var generation by mutableIntStateOf(0)

    /** Read this as a `remember` key to be re-run when the answers move. */
    val revision: Int get() = generation

    /**
     * Moves for one package when its answer really changed (installed, removed, updated). The
     * icon cache above this layer keys on it, so one app changing drops that app's pictures and
     * no other's.
     */
    private val iconStamps = ConcurrentHashMap<String, Int>()

    fun iconStamp(pkg: String): Int = iconStamps[pkg] ?: 0

    /**
     * The launcher icon drawn into a [px] square, or null when the app is not on the phone or its
     * icon cannot be drawn. Blocking: call it off the main thread.
     *
     * A drawable is asked for afresh each time rather than kept: a shared one is mutated by
     * drawing (its bounds), and rows are rasterised on several threads at once. The pixels are
     * kept by the one cache that draws them, sized to what is drawn, not here.
     */
    fun iconBitmap(
        context: Context,
        pkg: String,
        px: Int,
    ): Bitmap? = runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(px, px) }.getOrNull()

    fun cachedInfo(
        context: Context,
        pkg: String,
    ): Info {
        // Touched so that a composable reaching this through a helper subscribes too, rather than
        // only the call sites that pass `revision` as a key.
        @Suppress("UNUSED_EXPRESSION")
        generation
        return infoCache.getOrPut(pkg) { info(context, pkg) }
    }

    /**
     * Reads what [pkgs] are into the cache off the main thread, so the rows that ask for them
     * next find an answer instead of calling PackageManager while the list is being laid out.
     *
     * Only the ones not cached yet are read, and the generation moves once at the end, on the
     * main thread, so a screen redraws once for the whole batch rather than once per package.
     * [cachedInfo] still answers synchronously for anything this has not reached.
     */
    suspend fun warm(
        context: Context,
        pkgs: Collection<String>,
    ) {
        val missing = pkgs.filter { it.isNotBlank() && !infoCache.containsKey(it) }.distinct()
        if (missing.isEmpty()) return
        val app = context.applicationContext
        withContext(Dispatchers.IO) {
            for (pkg in missing) infoCache.putIfAbsent(pkg, info(app, pkg))
        }
        withContext(Dispatchers.Main) { generation++ }
    }

    /**
     * Re-reads everything already cached, and says whether any of it moved.
     *
     * Called when TestTrack returns to the front, because that is the far side of the one event
     * this cache cannot observe: the tester tapped Install, went to Play, and came back. There is
     * no broadcast for "an app you asked about earlier now exists" that does not cost a receiver
     * and a permission.
     *
     * The generation moves only when an answer genuinely changed, so the ordinary resume costs one
     * PackageManager call per row and recomposes nothing. An uninstall is caught by the same pass,
     * in the same way.
     */
    fun refresh(context: Context) {
        var moved = false
        for (pkg in infoCache.keys.toList()) {
            val fresh = info(context, pkg)
            if (fresh != infoCache[pkg]) {
                infoCache[pkg] = fresh
                // Its icon may be new, or has appeared where there was none: only this package's
                // pictures are dropped, and the rows redraw from the moved generation below.
                iconStamps.merge(pkg, 1, Int::plus)
                moved = true
            }
        }
        if (moved) generation++
    }

    fun info(
        context: Context,
        pkg: String,
    ): Info {
        val pm = context.packageManager
        return try {
            val p = pm.getPackageInfo(pkg, 0)
            Info(
                installed = true,
                firstInstall = p.firstInstallTime,
                // getInstallSourceInfo is API 30. runCatching would swallow the NoSuchMethodError
                // on anything older and report every install as sourceless, which reads the same
                // as a sideload, so ask the older question there instead of guessing.
                installer =
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            pm.getInstallSourceInfo(pkg).installingPackageName
                        } else {
                            @Suppress("DEPRECATION")
                            pm.getInstallerPackageName(pkg)
                        }
                    }.getOrNull(),
                label = runCatching { pm.getApplicationLabel(p.applicationInfo!!).toString() }.getOrNull(),
                versionCode =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        p.longVersionCode
                    } else {
                        @Suppress("DEPRECATION")
                        p.versionCode.toLong()
                    },
                versionName = p.versionName,
            )
        } catch (_: PackageManager.NameNotFoundException) {
            Info(installed = false)
        }
    }

    /** Opens the app's launcher activity. False if it isn't installed or has no launchable entry. */
    fun launch(
        context: Context,
        pkg: String,
    ): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }

    /** How a round's attempt to open an app went. */
    sealed interface Opened {
        data object Yes : Opened

        data object NotInstalled : Opened

        /** Installed, but with no launcher entry to open. */
        data object NoLauncher : Opened

        data class Failed(
            val why: String,
        ) : Opened
    }

    /**
     * Opens the app for a round, kept out of the recents list so the tested apps do not pile up
     * behind the round. Never throws: a launch that fails comes back as [Opened.Failed].
     */
    fun openForRound(
        context: Context,
        pkg: String,
    ): Opened {
        if (!info(context, pkg).installed) return Opened.NotInstalled
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return Opened.NoLauncher
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        return try {
            context.startActivity(intent)
            Opened.Yes
        } catch (e: Exception) {
            Opened.Failed(e.javaClass.simpleName)
        }
    }
}
