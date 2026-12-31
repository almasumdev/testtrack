package com.eazyverse.testtrack.domain

/*
 * Words the app and the server share, which the pure rules and the screens read as well as the wire.
 */

/** The first testers group: what a payload without `tester_group` means, and all an older server has. */
const val FIRST_GROUP = "g1"

/** The server's sentence keys the app looks for, whatever code they come with. */
const val MOVE_NOT_VISIBLE = "app.move_not_visible"
const val CHECKS_PAUSED = "play.checks_paused"
