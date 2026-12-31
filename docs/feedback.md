# Feedback

> **This is the plan, not the state.** Written before any of it was built and kept as the record of what was decided and why. For what actually runs and how the app talks to it, see [architecture.md](architecture.md).

> **Current since 23 October 2026:** feedback is left on Google Play again. A closed test's
> tester sends the developer private feedback on Play after two minutes in the app. A live app's
> tester rates and reviews it publicly, paced like a real user: five minutes over two calendar
> days of use (at least 20 hours after taking it), and the app kept installed for
> three days after (checked by the phone) before an unanswered review approves itself; otherwise
> it approves itself after seven days. The proof is a screenshot of what was left on Play, taken
> with the floating camera over Play or chosen from the gallery; a note for the developer is
> optional. Owners are told plainly that Google does not allow rewarding reviews. The numbers
> live in the backend's `app/core/rules.py`. Anybody may take a review while it has a slot, and a
> slot is held only once the app is installed for it, so the first to install gets it.
>
> **Since 24 October 2026:** an install is reported from anywhere in TestTrack, not only the
> review's own page, so somebody who installs and goes straight into the app still holds the
> slot. A review runs out a day (closed) or three days (live) after its install, not after it was
> opened. One only opened and then given up or run out held nothing, so the feed offers it again
> and taking it starts it over. A live review used on two days opens its last step on the
> server's sweep once its hours have passed, and the reviewer is told, rather than waiting for the
> phone to report more use. The owner is told when a review accepts itself.
>
> From 10 to 23 October paid work was private written feedback in TestTrack with a screenshot of
> the tested app; that is no longer the flow.

Circle's paid half, redesigned. Decided September 2026.

## What it is for

Not a comment box. The point of Feedback is to get somebody a **real Play Store review** if their
app is live, or **written developer feedback** if it is still in closed testing. Those are the two
things that actually move an app: one is what Google counts, the other is what fixes it.

So a review is not typing a paragraph. It is a job with steps, and the app walks somebody through
it.

## The flow

When a reviewer takes a post, a page opens and steps them through it. Each step unlocks the next.

```
1  Be eligible      Signed in with the right Gmail, in the testers group
                    where the app is still in closed testing.

2  Install it       From Play, through our button. Verified on the phone:
                    the package is present and the installer is Play.

3  Use it           Thirty seconds minimum, no maximum. Counted by
                    UsageStatsManager, the same way a daily proof is.

                    Nothing drags them back. They stay as long as they
                    like; when they return, the time is checked and the
                    next step is open.

                    A floating button rides over the app the whole time,
                    for capturing a screenshot whenever they want one.

4  Leave it         Production: our button opens the Play listing at the
                    review sheet. Closed testing: they write it here.

5  Prove it         A screenshot. Taken after leaving the review, of the
                    review itself, which is what the floating button in
                    step 3 is for.
```

**The floating button is the part worth getting right.** Asking somebody to leave the app, find
the screenshot key, and come back is three chances to lose them. A button that is already there
while they are reading the Play page is one tap.

## The note for testers

"For testers" on Ask for feedback is optional, up to 200 characters, and often holds a test sign-in.
While the request is open its owner can change, add or empty it on the request's own page, three
times a day (1 January 2027). Testers with a review in progress are notified, a tap opens their
review, and that page reads the note again each time it is shown.

## Whether the app is live

Asked of the owner when they post, in their own words rather than as a dropdown of jargon:

> **My app is live on Play Store**: reviewers will be sent to leave a public review.

Unticked means closed testing, and reviewers write feedback in the app instead. It is asked rather
than detected because nothing on a stranger's phone can see which track an app is on, and the
owner is the only person who actually knows.

## Getting paid

The poster pays, the reviewer earns, as now. What changes is when.

```
reviewer submits  ->  owner has 2 days to approve or reject
                      approved      -> tix paid
                      no answer     -> auto approved after 2 days, tix paid
                      rejected      -> held; the reviewer answers, the team decides
```

**Auto-approval after two days is deliberate.** An owner who simply never looks would otherwise be
able to keep every review for nothing, and the reviewer has already done the work.

## Refused reviews

Members no longer vote on these (22 December 2026): the TestTrack team decides, on the web panel.

- **The reviewer answers first.** They have 24 hours to answer once, with words, a screenshot or
  both. The server sends the end of that time as `answer_until`, and answers 409 `answer_over` after it.
- **Then the team decides.** Whoever it decides against pays up to 15 tix. The owner's are held
  from the refusal on.
- **The owner can take it back** until the team has decided.

## The scam, and what stops it

The obvious worry is a faked screenshot. It is not the real one. The real one is an **owner who
rejects an honest review to avoid paying**, and **one person being both sides through a second
account**.

Four rules, and none of them relies on a person noticing:

**One review per app per device.** Not per account. A second account on the same phone cannot
review the same app twice. This is the one that kills the cheapest farming outright, and it works
because `data/Device.kt` already produces a stable salted hash of `ANDROID_ID`.

**The reviewer's device must not be one of the owner's.** If the fingerprint matches any device
that owner has ever signed in from, the review is refused before it starts rather than judged
afterwards.

**Install and use are verified on the phone.** The package must genuinely be there, installed by
Play, with real foreground time behind it. The screenshot stops being the only evidence and
becomes the last of three, which is what makes forging it pointless.

**Rejecting costs the owner a stake.** A rejection holds some of their tix. Upheld, they get it
back. Overturned, they lose it. An honest rejection is free and a dishonest one is expensive, which
is the only arrangement that makes the button safe to offer.

What none of this can do is read the Play Store. Nobody outside Google can see whether a review
exists, which is why this is a chain of cheap checks rather than one true one.

## What it needs from the phone

All of it already exists for something else:

| | |
| --- | --- |
| `Device.fingerprint()` | the device rules |
| `InstalledApps.info()` | present, and installed by Play |
| `UsageStatsManager` | the thirty seconds |
| the overlay permission | the floating screenshot button |
| `GroupGate` | testers-group membership |
