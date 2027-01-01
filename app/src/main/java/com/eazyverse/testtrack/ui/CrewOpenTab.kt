package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Users
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.CardPlace
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.labelLines
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Barlow
import com.eazyverse.testtrack.ui.theme.Tt

/** Tags the header's text column, so a test can hold it to the 40dp of the icon beside it. */
internal const val CREW_HEAD_TAG = "crew-open-head"

/**
 * The crew taking seats, and what taking one means.
 *
 * One card: the crew nearest to starting and when it likely starts, how full it is, and then either
 * what the account still needs before a seat (CrewJoinChecklist) or what a seat means with one way
 * in. When none is filling the card says a seat starts one, because that is what happens, and a tab
 * with nothing on it would read as there being nowhere to go.
 *
 * No roster here. Who is already in a crew you have not joined is a list of strangers, and the
 * server does not send it to anybody outside the crew anyway. What takes its place is the deal
 * itself, which is what somebody standing here is trying to work out.
 */
@Composable
fun CrewOpenTab(
    vm: CrewViewModel,
    actions: CrewActions,
    guide: CrewGuide = CrewGuide(),
    /** Running crews with volunteer spots, under the crew taking seats; none without it. */
    volunteers: VolunteerSection? = null,
) {
    val notificationsOff = rememberNotificationsOff()
    val list = rememberLazyListState()
    val card = rememberTopCard(CardPlace.CREW, list)
    val carded = card.inList
    val allow = !vm.firstLoad && !guide.join.signedOut && !guide.join.permissions
    val notify = vm.running > 0 && notificationsOff
    val places = remember { SpotPlaces() }
    val over = listOf(carded, guide.move, notify, allow).count { it }
    ShowSpot(list, volunteers, places, over)
    // The crew box stands after the setup under way, where there is one.
    AnswerSeatAsk(vm, actions, guide, list, box = over + if (volunteers?.setup != null) 1 else 0)
    LazyColumn(
        Modifier.fillMaxSize(),
        state = list,
        // The card's own item brings the gap under it, and its room above.
        contentPadding = PaddingValues(top = if (carded) 4.dp else 12.dp, bottom = Gutter + dockRoom()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        topCard(card, before = 8.dp, after = 0.dp, shown = carded)
        // First of all, and it goes by itself once joined.
        if (guide.move) {
            item(key = "move") {
                AskRow(
                    tr(R.string.sys_move_title_join),
                    tr(R.string.seat_open_move_line),
                    guide.onMove,
                    Modifier.padding(horizontal = Gutter),
                    icon = Lucide.Users,
                    trailing = { RowPill(tr(R.string.you_group_join), PillKind.SOLID, touchTarget = false, onClick = guide.onMove) },
                    // Our own words, so all of them, whatever the language and the text size.
                    lines = Int.MAX_VALUE,
                    warn = true,
                )
            }
        }
        // The notification tile lives here, in the list, and only while it draws, so no empty item adds a gap.
        if (notify) {
            item(key = "notifications") { TestingNotifications(Modifier.padding(horizontal = Gutter)) }
        }
        // A reminder, not a step: nothing stops a seat, but the first night needs both switches.
        if (allow) {
            item(key = "allow") {
                AskRow(
                    tr(R.string.seat_open_first_night),
                    tr(R.string.seat_open_allow_line),
                    guide.onAllow,
                    Modifier.padding(horizontal = Gutter),
                    icon = Lucide.Moon,
                    trailing = { RowPill(tr(R.string.seat_open_allow), PillKind.SOFT, touchTarget = false, onClick = guide.onAllow) },
                )
            }
        }
        // A setup under way has a clock on it, so it comes before any offer.
        volunteers?.let { volunteerSetup(it) }
        // The guide below is the app's own words and needs nothing from the server; only the box waits.
        item {
            LoadSwap(vm.firstLoad) { waiting ->
                if (waiting) {
                    CrewOpenCardLoading()
                    return@LoadSwap
                }
                Box(Modifier.padding(horizontal = Gutter)) { OpenCrewCard(vm, actions, guide) }
            }
        }

        volunteers?.let { volunteerSpots(it, places) }
        crewGuide(vm.open?.runDays ?: CrewRules.RUN_DAYS, nextSize(vm.open))
    }
}

/**
 * Brings the volunteer spot somebody asked to see into view, once the list of them is here. [over] is
 * how many items the list has before the setup under way, where there is one, and the crew box; the
 * volunteer heading comes after those, and the rows, which are one item, after it. A spot that is
 * gone by the time the list has been read is said in one line, over the ones that are left; one still
 * there opens what a tap on it would: the sheet that starts it, or the reader's own setup or crew.
 */
@Composable
private fun ShowSpot(
    list: LazyListState,
    volunteers: VolunteerSection?,
    places: SpotPlaces,
    over: Int,
) {
    val host = LocalTopCard.current ?: return
    val spots = volunteers?.spots
    var inView by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(host.spot, spots, volunteers?.failed, volunteers?.loading) {
        val crewId = host.spot ?: return@LaunchedEffect
        val failed = volunteers?.failed == true
        if (spots == null && !failed) return@LaunchedEffect
        // The tab reads the list again as it shows: let that begin, so an older list is not taken for the answer.
        repeat(2) { withFrameNanos {} }
        val asked = spots.orEmpty().firstOrNull { it.crewId == crewId }
        val settingUp = volunteers?.setup?.crewId == crewId
        val reading = volunteers?.loading == true
        if (asked == null && reading) return@LaunchedEffect
        if (inView != crewId) {
            if (settingUp) {
                // Over the crew box, and mostly in sight already.
                if (!list.shows(over)) list.animateScrollToItem(over)
            } else if (volunteers?.listed == true) {
                list.animateScrollToItem(over + (if (volunteers.setup != null) 1 else 0) + 1)
                // Then this row is taken to where the first one stands.
                val down = places.top(crewId)
                if (asked != null && down > 0f) list.animateScrollBy(down)
            }
            inView = crewId
        }
        // From the list of before: whether it is still there is known once the new one is in.
        if (reading) return@LaunchedEffect
        if (asked == null && !failed) Snacks.info(tr(R.string.srv_volunteer_no_room))
        inView = null
        host.spotReached()
        if (asked != null) volunteers?.open(asked)
    }
    // Left before the list came: it is not asked for again.
    DisposableEffect(host) { onDispose { host.spotReached() } }
}

/** Whether the whole item at [index] is on screen. */
internal fun LazyListState.shows(index: Int): Boolean {
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return false
    return item.offset >= 0 && item.offset + item.size <= layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
}

/** The card: the crew and when it likely starts, its seats, then what is still missing, or the terms and the way in. */
@Composable
private fun OpenCrewCard(
    vm: CrewViewModel,
    actions: CrewActions,
    guide: CrewGuide,
) {
    val crew = vm.open
    CrewCard(padding = PaddingValues(16.dp)) {
        CrewOpenHeader(crew)
        Spacer(Modifier.height(14.dp))
        SeatCountTiles(crew?.filled ?: 0, crew?.taken ?: 0, nextSize(crew), icons = crew?.icons.orEmpty())
        Spacer(Modifier.height(14.dp))
        when (val face = crewBoxFace(vm.inOpen, vm.blockedCrew, vm.blocked, guide.join.missing, guide.move)) {
            CrewBoxFace.InCrew ->
                OpenStatusRow(
                    ok = true,
                    tr(R.string.seat_open_in_crew),
                    tr(R.string.seat_open_in_lobby),
                    onClick = { vm.showTab(CrewPhase.LOBBY) },
                )
            is CrewBoxFace.WaitsIn ->
                OpenStatusRow(
                    ok = false,
                    tr(R.string.seat_waits_in, crewShown(face.crew)),
                    tr(R.string.seat_open_another_later),
                )
            // An older server sends only its sentence, which can run long, so it gets three lines.
            is CrewBoxFace.Waiting -> OpenStatusRow(ok = false, tr(R.string.seat_open_waiting), face.sentence, noteLines = 3)
            is CrewBoxFace.Missing ->
                CrewJoinChecklist(face.steps, guide.join.signedOut, guide.join.tix) { step ->
                    when (step) {
                        JoinStep.SIGN_IN -> guide.onSignIn()
                        JoinStep.GROUP -> guide.onJoin()
                        JoinStep.APP -> guide.onAddApp()
                        JoinStep.TIX -> guide.onCircle()
                    }
                }
            CrewBoxFace.Terms -> {
                CrewSeatTerms(nextSize(crew))
                Spacer(Modifier.height(14.dp))
                FloatingActionBar(
                    label = if (crew != null) tr(R.string.seat_take_seat) else tr(R.string.seat_take_seat_start),
                    onClick = actions.onTakeSeat,
                    icon = rememberVectorPainter(Lucide.Plus),
                    gutter = 0.dp,
                    busy = actions.seatBusy,
                )
            }
        }
    }
}

private val EstimateStyle = TextStyles.DeveloperStyle
private val QuietStyle = tileStyle(12.5f, 14f, FontWeight.Normal)

/** Icon tile, then the crew's name and seats on one line and when it likely starts under it: 19 + 2 + 14 = 35dp. */
@Composable
internal fun CrewOpenHeader(crew: Crew?) {
    val t = Tt.colors
    val estimate = crew?.let { startEstimate(it.likelyFullAt, it.likelyBasis) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(Lucide.Users, 40.dp, glyph = 20.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).testTag(CREW_HEAD_TAG)) {
            // Only the name gives way to an ellipsis; the seats left are the answer and stay whole.
            val line =
                crew?.let {
                    aroundCrew(R.string.seat_open_seats_after_name, crewShown(it.name), seatsLeftText(it.size - it.taken, it.size))
                }
            if (line != null && LocalDensity.current.fontScale > 1.3f) {
                // Two whole lines at big text, or the name would shrink to its dots.
                Text(line.text + line.crew + line.tail, style = AppTileName, color = t.text)
            } else {
                Row {
                    if (!line?.text.isNullOrEmpty()) {
                        Text(line.text, style = AppTileName, color = t.text, maxLines = 1, softWrap = false)
                    }
                    Text(
                        line?.crew ?: tr(R.string.seat_open_no_crew),
                        Modifier.weight(1f, fill = false),
                        style = AppTileName,
                        color = t.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (line != null) {
                        Text(line.tail, style = AppTileName, color = t.text, maxLines = 1, softWrap = false)
                    }
                }
            }
            if (crew == null || estimate != null) Spacer(Modifier.height(2.dp))
            when {
                crew == null -> QuietLine(tr(R.string.seat_open_new_crew))
                estimate == null -> Unit
                !estimate.known -> QuietLine(estimate.text)
                else ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Lucide.Clock, null, Modifier.size(11.dp), tint = t.accentInk)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            estimate.text,
                            style = EstimateStyle,
                            color = t.accentInk,
                            maxLines = labelLines(1),
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
            }
        }
    }
}

@Composable
private fun QuietLine(text: String) =
    Text(text, style = QuietStyle, color = Tt.colors.text3, maxLines = labelLines(1), overflow = TextOverflow.Ellipsis)

private val TermsStyle = TextStyle(fontFamily = Barlow, fontSize = 13.sp, lineHeight = 18.sp)
private const val INFO_MARK = "info"

/**
 * What a seat costs and what comes back, in short lines. The info icon sits inline at the start of
 * the first one, so a wrapped line runs back to the left edge instead of hanging under the icon.
 */
@Composable
internal fun CrewSeatTerms(
    /** The size of the crew the seat is in. */
    size: Int,
    modifier: Modifier = Modifier,
) {
    val t = Tt.colors
    val bold = SpanStyle(fontWeight = FontWeight.SemiBold, color = t.text)
    // 16dp of icon and 6dp of gap, as one inline slot at the start of the text.
    val icon =
        mapOf(
            INFO_MARK to
                InlineTextContent(Placeholder(22.sp, 16.sp, PlaceholderVerticalAlign.TextCenter)) {
                    Box(Modifier.fillMaxSize()) {
                        Icon(Lucide.Info, null, Modifier.size(16.dp).align(Alignment.CenterStart), tint = t.accentInk)
                    }
                },
        )
    val cost = CrewRules.SEAT_COST
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            styledN(R.plurals.seat_terms_cost, cost, b = bold, inline = INFO_MARK, alt = tr(R.string.seat_terms_info_alt)),
            style = TermsStyle,
            color = t.text2,
            inlineContent = icon,
        )
        TermsBullet(styled(R.string.seat_terms_leave, b = bold))
        TermsBullet(styled(R.string.seat_terms_finish, b = bold))
        Text(
            styledN(R.plurals.seat_terms_start, size, b = bold),
            style = TermsStyle,
            color = t.text2,
        )
    }
}

/** A small indented row: a 4dp dot in the quiet ink, then the line. Lines up under the text, not the icon. */
@Composable
private fun TermsBullet(line: AnnotatedString) {
    val t = Tt.colors
    Row(Modifier.padding(start = 22.dp)) {
        // Centred on the first 18sp line: (18 - 4) / 2 from its top.
        Box(Modifier.padding(top = 7.dp).size(4.dp).background(t.text3, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(
            line,
            style = TermsStyle,
            color = t.text2,
        )
    }
}

/**
 * A hairline row in the card: a tick when you are in this crew (a tap goes to the Lobby), an
 * hourglass when your app waits elsewhere (nothing to tap). Two lines beside a 36dp tile.
 */
@Composable
private fun OpenStatusRow(
    ok: Boolean,
    title: String,
    note: String,
    onClick: (() -> Unit)? = null,
    noteLines: Int = 1,
) {
    val t = Tt.colors
    Row(
        Modifier
            .fillMaxWidth()
            .tileFrame()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (ok) t.okBg else t.tile),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (ok) Lucide.Check else Lucide.Hourglass, null, Modifier.size(18.dp), tint = if (ok) t.ok else t.tileInk)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = tileStyle(14f, 19f, FontWeight.SemiBold),
                color = t.text,
                maxLines = labelLines(1),
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                note,
                style = tileStyle(12.5f, 15f, FontWeight.Normal),
                color = t.text3,
                maxLines = noteLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onClick != null) {
            Spacer(Modifier.width(8.dp))
            Icon(Lucide.ChevronRight.mirrored(), null, Modifier.size(18.dp), tint = t.text4)
        }
    }
}

/** What the Open tab needs from outside the crew: what the account has, and what each step does. */
class CrewGuide(
    val join: CrewJoinState = CrewJoinState(),
    val onSignIn: () -> Unit = {},
    /** The testers group: its dialog. */
    val onJoin: () -> Unit = {},
    val onAddApp: () -> Unit = {},
    /** Circle, where reviews earn tix. */
    val onCircle: () -> Unit = {},
    val onAllow: () -> Unit = {},
    /** Still to join our new testers group: an amber row over the list, and what it does. */
    val move: Boolean = false,
    val onMove: () -> Unit = {},
)
