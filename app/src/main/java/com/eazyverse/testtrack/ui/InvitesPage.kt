package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.UserPlus
import com.composables.icons.lucide.UserX
import com.eazyverse.testtrack.domain.InviteStatus
import com.eazyverse.testtrack.domain.InvitedPerson
import com.eazyverse.testtrack.domain.invitedLead
import com.eazyverse.testtrack.domain.invitedLine
import com.eazyverse.testtrack.domain.shortDate
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.InviteViewModel
import com.eazyverse.testtrack.viewmodel.InvitesViewModel
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * Invite a developer, opened from the You page: what invites earned, Share my link, the people who
 * joined from it and where each stands, then how invites pay. The invite info is borrowed from the
 * You page's model, so the figures and terms are already there when the page opens.
 */
@Composable
fun InvitesScreen(
    onBack: () -> Unit,
    invite: InviteViewModel,
    vm: InvitesViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        vm.load()
        invite.load(context)
    }
    InvitesBody(
        earned = invite.info?.earned,
        invited = invite.info?.invited,
        startDays = invite.info?.startDays ?: 60,
        terms = invite.row?.terms.orEmpty(),
        people = vm.people,
        more = vm.more,
        failed = vm.failed,
        onShare = { scope.launch { shareInviteLink(context, invite, signedIn = true) } },
        onRetry = {
            vm.load()
            invite.load(context)
        },
        onBack = onBack,
    )
}

/** The page drawn from plain values, in every state it has. */
@Composable
fun InvitesBody(
    /** The tix invites have paid and the people who joined; null until the server has answered. */
    earned: Int?,
    invited: Int?,
    startDays: Int,
    terms: List<String>,
    people: List<InvitedPerson>?,
    more: Boolean,
    failed: String?,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val t = Tt.colors
    // Read once, so the days left do not shift while the page is open.
    val now = remember { Instant.now() }
    val videoGone = rememberSpotGone(HowToPlace.INVITES_SCREEN)
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { PageBar("Invite a developer", onBack) },
    ) { padding ->
        val page = Modifier.fillMaxSize().padding(padding)
        val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        if (people == null && failed != null) {
            Box(page) { RobotOffline("Your invites didn't load", onRetry = onRetry) }
            return@Scaffold
        }
        LazyColumn(
            page,
            contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 8.dp, bottom = Gutter * 2 + navBar + dockRoom()),
        ) {
            // Without the figures after the list came, the card would only shimmer for good.
            if (earned != null || people == null) item { Figures(earned, invited) }
            item {
                Spacer(Modifier.height(12.dp))
                Primary("Share my link", onClick = onShare)
            }
            // The how-to video's tile: its own card after Share my link, gone for good once closed.
            if (!videoGone) {
                item(key = "howto-invites") {
                    HowToSpot(HowToPlace.INVITES_SCREEN, topGap = 12.dp)
                }
            }
            item {
                SectionHeading(
                    "People you invited",
                    // The server's total, not the list's size: the list is cut at the newest 50.
                    count = if (people.isNullOrEmpty()) null else invited ?: people.size,
                    top = MeHeadingTop,
                    bottom = MeHeadingBottom,
                )
            }
            when {
                people == null -> item { PeopleRowsLoading("Loading your invites", rows = 5) }
                people.isEmpty() ->
                    item {
                        CrewCard {
                            RobotState(
                                Prop.Letter,
                                "No one yet",
                                "When a developer signs up with your link, they show up here.",
                                fill = false,
                                compact = true,
                                pad = PaddingValues(0.dp),
                            )
                        }
                    }
                else ->
                    items(people, key = { it.id }) { p ->
                        Box(Modifier.padding(bottom = 8.dp)) { PersonRow(p, now, startDays) }
                    }
            }
            if (more) {
                item {
                    Text(
                        "Showing your newest 50.",
                        Modifier.padding(top = 4.dp, start = 2.dp),
                        style = TextStyles.PageLine,
                        color = t.text3,
                    )
                }
            }
            if (terms.isNotEmpty()) {
                item { SectionHeading("How invites pay", top = MeHeadingTop, bottom = MeHeadingBottom) }
                items(terms.size) { i ->
                    Text(
                        terms[i],
                        Modifier.padding(top = if (i == 0) 0.dp else 8.dp),
                        style = TextStyles.PageLine,
                        color = t.text2,
                    )
                }
            }
        }
    }
}

/** What invites earned, and how many people joined. A null figure is one still on its way. */
@Composable
private fun Figures(
    earned: Int?,
    invited: Int?,
) {
    val t = Tt.colors
    CrewCard {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Figure(earned?.toString(), "tix", "Earned from invites", Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight().background(t.cardLine))
            Figure(invited?.toString(), null, "Invited", Modifier.weight(1f).padding(start = 16.dp))
        }
    }
}

@Composable
private fun Figure(
    value: String?,
    unit: String?,
    label: String,
    modifier: Modifier = Modifier,
) {
    val t = Tt.colors
    Column(modifier) {
        if (value == null) {
            Box(Modifier.height(22.dp), contentAlignment = Alignment.CenterStart) {
                Skeleton(width = 46.dp, height = 19.dp)
            }
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, style = TextStyles.RecordValue, color = t.text, maxLines = 1)
                if (unit != null) {
                    Spacer(Modifier.width(3.dp))
                    Text(unit, style = TextStyles.ChoiceLabel, color = t.text3, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = TextStyles.RecordLabel, color = t.text3, maxLines = 2)
    }
}

/** One invited person: face, name, where their invite stands, and the day they joined. */
@Composable
private fun PersonRow(
    p: InvitedPerson,
    now: Instant,
    startDays: Int,
) {
    val t = Tt.colors
    val gone = p.status == InviteStatus.GONE
    val name = p.name.ifBlank { if (gone) "Deleted account" else "A developer" }
    val ink =
        when (p.status) {
            // The accent as ink in both themes: accentInk is near the text colour in light.
            InviteStatus.WAITING, InviteStatus.IN_CREW -> t.primary
            InviteStatus.PAID -> Tone.OK.ink()
            else -> t.text2
        }
    val joined = p.joinedAt?.let { shortDate(it) }
    TileRow(
        Lucide.UserPlus,
        name,
        subtitleRich = stateLine(invitedLine(p, now, startDays = startDays), ink),
        leading = {
            if (gone) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(t.tile),
                    contentAlignment = Alignment.Center,
                ) { Icon(Lucide.UserX, null, Modifier.size(18.dp), tint = t.text4) }
            } else {
                Avatar(p.photo, initialOf(name), size = 36.dp)
            }
        },
        trailing = joined?.let { { Text(it, style = TextStyles.DeveloperStyle, color = t.text4, maxLines = 1) } },
    )
}

/** A status line with its state word in [ink] and semibold, and the rest in the row's own colour. */
private fun stateLine(
    line: String,
    ink: Color,
): AnnotatedString =
    buildAnnotatedString {
        val lead = invitedLead(line)
        withStyle(SpanStyle(color = ink, fontWeight = FontWeight.SemiBold)) { append(line.substring(0, lead)) }
        append(line.substring(lead))
    }
