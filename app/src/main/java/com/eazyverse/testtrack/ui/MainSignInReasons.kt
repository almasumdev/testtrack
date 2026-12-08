package com.eazyverse.testtrack.ui

/** What the shell's sign-in sheet says, for each place that asks for it (see [MainShell]). */
internal val AskFeedbackReason =
    SignInReason(
        title = "Sign in to ask for feedback",
        why =
            "You ask for feedback on one of your own apps and pay for it in tix, so you need to " +
                "sign in first.",
    )

internal val ReviewAppsReason =
    SignInReason(
        title = "Sign in to review apps",
        why =
            "Each review you finish pays you tix, kept on your account. You can browse Circle " +
                "without signing in.",
    )

internal val WaitingReason =
    SignInReason(
        title = "Sign in to see what is waiting",
        why =
            "Here you see reviews of your apps and cases you are asked to decide. You can browse " +
                "the rest of Circle without signing in.",
    )

internal val JoinCrewReason =
    SignInReason(
        title = "Sign in to join a crew",
        why =
            "A seat, the apps to open each night and the crews you have finished all belong to " +
                "your account. You can look at the Open tab without signing in.",
    )

internal val MyAppsReason =
    SignInReason(
        title = "Sign in to see your apps",
        why =
            "Here you see the apps you have added and how their tests are going. You can browse " +
                "the rest of TestTrack without signing in.",
    )

internal val RecordReason =
    SignInReason(
        title = "Sign in to see your record",
        why =
            "Here you see your level, your tix and what you have done. You can browse the rest of " +
                "TestTrack without signing in.",
    )

internal val AddAppReason =
    SignInReason(
        title = "Sign in to add an app",
        why = "The apps you add belong to your account, so you need to sign in first.",
    )
