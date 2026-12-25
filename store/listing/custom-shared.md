# Custom store listing for links we share ourselves

Live in Play Console since December 2026. Text updated 2026-12-25 (20 tix a night, our team settles disputes); English only. When store/listing/en.md changes, change this page by hand in Play Console too. Plan: docs/aso-plan-2026-11.md, week 2 agent item 3.

Purpose: people who arrive from a link we post (Reddit, Discord, the invite link) show up as their own row in Store performance, apart from search. The text is the same as the default English listing, so this changes nothing about how the app looks to them. It only lets us count them. Nothing changes in search.

Custom listings are made by hand in Play Console. mkit cannot create them, and `mkit listing apply` never touches them.

## Fields

Listing name (internal, only you see it):

```
Shared links
```

URL name, if the form asks for one (lowercase, no spaces):

```
shared-links
```

Targeting: a link only. Do not add any country or region. (If Play makes you pick a target, choose the option that gives the listing its own URL and nothing else.)

Title: custom listings keep the app's own title. If the form shows a title field, leave it as it is.

Short description (77 of 80 characters, same as en):

```
Get 12 testers for your app in a free closed testing community of developers.
```

Full description (3941 of 4000 characters, identical to store/listing/en.md):

```
Need 12 testers for 14 days? TestTrack is a free closed testing community where Android developers test each other's apps every day. Get 12 testers who really open your app, and honest feedback from people who build apps too.

On a new personal developer account, Google Play asks for a closed test with at least 12 testers, opted in for 14 days in a row, before you can apply for production access. (It used to be 20 testers.) Finding twelve people is hard. Keeping them opening your app on day nine is harder. TestTrack works because it is a closed testing community of people in your position: they need testers too.

HOW A CREW WORKS

A crew is 15 developers, each bringing one app that is in closed testing. While it fills, members join each other's tests on Google Play and share test logins. If an app won't install for others, two reports send it back to its owner to fix before anyone's 14 days begin.

When all 15 seats are taken, the crew starts at midnight in your own time zone. Each day you open the other 14 apps. Open all takes you through them one by one. Each app stays open for 20 seconds and TestTrack takes one picture of it at a random moment, so the round takes a few minutes. TestTrack reminds you in the evening if any are left.

Leave three or more apps unopened, or open none, and that day is missed. One missed day is a warning. Two in a row and your app leaves the crew. Open every app on all 14 days and your seat's tix come back in full. A crew has 15 seats for a rule that asks for 12, so there is room if a couple of people drop out.

WHY YOUR TESTERS STAY

• Everyone in a crew depends on everyone else, so they keep opening your app for the same reason you keep opening theirs.
• Every open is proven by Android's own usage records and a picture of your app, not by a button anyone can tap.
• Your crew page shows who opened your app each day, with the picture from each visit.
• Record keeps every finished run for when you apply for production access.

MORE PEOPLE TESTING YOUR APP

• Volunteers: no app of your own yet? Join a crew with free spots as a volunteer app tester. Open every app each night and earn 20 tix for every full night.
• Private testers: while your crew runs, add friends or colleagues by email. They test only your app, and only you see their results.

REAL FEEDBACK FROM OTHER DEVELOPERS

Daily opens help you meet Google's rule. They don't tell you whether your app is any good. In the Circle, other developers use your app properly and write to you about it: what worked, what confused them, what broke. It is beta testing from people who know the difference between a bug and a preference.

Testers use your app on two different days before they write, and each piece of feedback comes with a screenshot. You approve it, or raise a dispute that our team settles. You can also be an app tester for others, which is how you earn tix.

FREE, WITH NOTHING TO BUY

TestTrack is a testers community app with nothing to sell. Crew seats and feedback requests cost tix, TestTrack's own credit. New accounts start with tix, and you earn more by giving feedback or volunteering. No paid plans, no in-app purchases, no ads. TestTrack is open source.

WHO IT'S FOR

Indie developers, students and small teams publishing their first app on a new personal account. If you want a testers community app that keeps your test moving, or honest beta testing before launch, TestTrack is for you.

GOOD TO KNOW

• Usage access lets TestTrack time each app you test. It checks only those apps.
• Each night Android asks once to share your screen, so TestTrack can take one picture of each crew app. Pictures are stored on our servers.
• You can browse open crews and the Circle without an account. Joining needs a Google sign-in.

TestTrack is an independent app and is not affiliated with Google. Finishing a closed test helps you meet the requirement, but Google Play decides production access.
```

Graphics: leave icon, feature graphic and screenshots on "use default".

## Steps in Play Console

1. Open Play Console, pick TestTrack.
2. Left menu: Grow users, then Store presence, then Custom store listings. (Search "custom store listings" in the console if the menu has moved.)
3. Press Create listing.
4. Name it "Shared links". For targeting pick the URL-only option, with no country.
5. Paste the short and full description above. Leave graphics on the default.
6. Save, then Publish.
7. After saving, Play shows the listing's own URL. Copy it exactly as Play shows it, and keep it in docs/aso-plan-2026-11.md, Log.

## The URL

The link has this form. The part after "listing=" is the URL name from the form:

```
https://play.google.com/store/apps/details?id=com.eazyverse.testtrack&listing=shared-links
```

Use the link as Play shows it. If Play gave a different name, use that.

- Reddit and Discord posts and the replies we write by hand: use this link in place of the plain one.
- The in-app invite link (plan week 2, item 2): add a referrer to the same link so the Install Referrer API can read it, for example `&referrer=utm_source%3Dinvite`. The plain play.google.com link, and the intent that opens Play from the app, name com.android.vending.
- Never use the link anywhere that needs the plain listing, such as the website badge or the support mail footer.

## Reading it

Store performance, then the custom listing filter (or the Traffic source view), shows visitors and installs for "Shared links" on their own. Compare the visitor numbers with the link clicks we know about. Ignore it for ranking: it does not affect search.
