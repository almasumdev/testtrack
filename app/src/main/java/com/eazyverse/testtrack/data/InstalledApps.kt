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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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
        /** From the same [android.content.pm.PackageInfo] read as everything else here: no extra cost. */
        val versionCode: Long = 0L,
        val versionName: String? = null,
        /** False only for [cachedInfo]'s first quick look, which does not ask where the copy came from. */
        val sourceKnown: Boolean = true,
    ) {
        /** Google Play put it here, and that has been read. What anything that counts goes by. */
        val fromPlay: Boolean get() = installed && sourceKnown && installer == PLAY

        /** Known to come from somewhere else. False until the source is read, so a row never warns early. */
        val sideloaded: Boolean get() = installed && sourceKnown && installer != PLAY
    }

    private const val PLAY = "com.android.vending"

    /**
     * Cached because a list of fourteen rows asks for this on every recomposition.
     *
     * The cache used to be justified by "an install lands as a fresh process anyway", which is
     * true of installing *this* app and not of installing any other. TestTrack sits in the
     * background the whole time the tester is in Play, so it comes back to the same process
     * holding the same answer it cached before they left: not installed. Hence [refresh].
     */
    private val infoCache = ConcurrentHashMap<String, Info>()

    /** Every read that fills the cache, one at a time, so an older answer never lands over a newer one. */
    private val reader = Dispatchers.IO.limitedParallelism(1)
    private val background = CoroutineScope(SupervisorJob() + reader)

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

    /**
     * The last known answer, for the UI: it never waits on a full read. A package never seen before
     * gets one quick look, and the rest is read in the background, which moves [revision].
     */
    fun cachedInfo(
        context: Context,
        pkg: String,
    ): Info {
        // Touched so that a composable reaching this through a helper subscribes too, rather than
        // only the call sites that pass `revision` as a key.
        @Suppress("UNUSED_EXPRESSION")
        generation
        infoCache[pkg]?.let { return it }
        val app = context.applicationContext
        val quick = lookUp(app, pkg, source = false)
        infoCache.putIfAbsent(pkg, quick)?.let { return it }
        if (!quick.sourceKnown) {
            background.launch { runCatching { if (store(pkg, info(app, pkg))) publish() } }
        }
        return quick
    }

    /**
     * Reads what [pkgs] are into the cache off the main thread, so the rows that ask for them
     * next find an answer without calling PackageManager while the list is being laid out.
     *
     * Only the ones not fully read yet are read, and the generation moves once at the end, on the
     * main thread, so a screen redraws once for the whole batch rather than once per package.
     */
    suspend fun warm(
        context: Context,
        pkgs: Collection<String>,
    ) = readInto(context, pkgs.filter { infoCache[it]?.sourceKnown != true })

    /** [warm] for an action that must not trust the cache: every one of [pkgs] is read again. */
    suspend fun reread(
        context: Context,
        pkgs: Collection<String>,
    ) = readInto(context, pkgs)

    private suspend fun readInto(
        context: Context,
        pkgs: Collection<String>,
    ) {
        val wanted = pkgs.filter { it.isNotBlank() }.distinct()
        if (wanted.isEmpty()) return
        val app = context.applicationContext
        val moved = withContext(reader) { wanted.count { store(it, info(app, it)) } > 0 }
        if (moved) publish()
    }

    /**
     * Re-reads everything already cached, off the main thread, and redraws if any of it moved.
     *
     * Called when TestTrack returns to the front and when an app lands on the phone: the tester
     * tapped Install, went to Play, and came back. Returns at once; the rows keep the last answer
     * until the new one is in.
     *
     * The generation moves only when an answer genuinely changed, so the ordinary resume costs one
     * PackageManager read per row and recomposes nothing. An uninstall is caught by the same pass,
     * in the same way.
     */
    fun refresh(context: Context) {
        val app = context.applicationContext
        background.launch {
            val moved = infoCache.keys.toList().count { runCatching { store(it, info(app, it)) }.getOrDefault(false) }
            if (moved > 0) publish()
        }
    }

    /** Keeps [fresh], and says whether the answer changed. Only called on [reader]. */
    private fun store(
        pkg: String,
        fresh: Info,
    ): Boolean {
        val old = infoCache.put(pkg, fresh)
        if (old == fresh) return false
        // A quick look filled in with its source is the same copy, so its icon stays.
        val before = if (old?.sourceKnown == false) old.copy(installer = fresh.installer, sourceKnown = true) else old
        // Its icon may be new, or has appeared where there was none: only this package's pictures
        // are dropped, and the rows redraw from the moved generation.
        if (before != null && before != fresh) iconStamps.merge(pkg, 1, Int::plus)
        return true
    }

    private suspend fun publish() = withContext(Dispatchers.Main) { generation++ }

    /** A full read from PackageManager. Blocking: from the main thread use [cachedInfo], [isInstalled] or [read]. */
    fun info(
        context: Context,
        pkg: String,
    ): Info = lookUp(context, pkg, source = true)

    /** A fresh [info] for an action that must not trust the cache, read off the main thread. */
    suspend fun read(
        context: Context,
        pkg: String,
    ): Info = withContext(Dispatchers.IO) { info(context, pkg) }

    /** Whether [pkg] is on the phone right now, and nothing else about it: cheap enough for a tap. */
    fun isInstalled(
        context: Context,
        pkg: String,
    ): Boolean = lookUp(context, pkg, source = false).installed

    /** [source] also asks who installed it, a second call into the system. */
    private fun lookUp(
        context: Context,
        pkg: String,
        source: Boolean,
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
                    if (!source) {
                        null
                    } else {
                        runCatching {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                pm.getInstallSourceInfo(pkg).installingPackageName
                            } else {
                                @Suppress("DEPRECATION")
                                pm.getInstallerPackageName(pkg)
                            }
                        }.getOrNull()
                    },
                versionCode =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        p.longVersionCode
                    } else {
                        @Suppress("DEPRECATION")
                        p.versionCode.toLong()
                    },
                versionName = p.versionName,
                sourceKnown = source,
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
        if (!isInstalled(context, pkg)) return Opened.NotInstalled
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
