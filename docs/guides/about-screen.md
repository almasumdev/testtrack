<!-- feature:inapp.about -->
# About screen: TestTrack's own rules

These sit on top of the shared guide (`mkit guide about`). Where the two disagree, this file wins for TestTrack.

The page is the shared kit's (`mkit.ui.AboutScreen`), in TestTrack's own colours and Barlow through `ui/theme/TestTrackKit.kt`. Two things are TestTrack's own:

- The mark is `drawable/testtrack_mark.xml`: the launcher foreground with its transparent safe-zone margin cropped off, no tile behind it. Its colours read on both grounds, so there is one copy.
- The community links below, in the kit page's `extra` slot, between the rating and the studio.

Privacy opens TestTrack's own policy, not the studio's, because this app has accounts and keeps data the studio's general page does not describe. Terms is the studio's.

## Community links

Community links on About use the real brand logos in brand colours on neutral tiles.

- This replaces the shared guide's "one outline icon set, one colour" rule for these links only. Every other mark on the page (envelope, globe on `eazyverse.com`, chevron, stars) stays as the shared guide says.
- The links sit in one block, "Join the community", set as the rating above it is: a centred heading in the same style (17, bold), one line (14 on 20), then the grid. Four across, a short last row centred, never a lone tile pushed to the left. Large text takes fewer across, so no word of a name is ever broken or cut, and four links then go two and two.
- The four links are WhatsApp, Telegram, Facebook and GitHub, in that order. The names are the brands' own, one word, the same in every language.
- WhatsApp, Telegram and Facebook open `https://eazyverse.com/testtrack/community/<place>`, and our website sends people on. A place's own invite never goes in the app, so a place can move without an app update.
- Each link is a 56dp tile with 16dp corners, filled with the neutral surface (`sheet`) inside a 1dp `cardLine` edge, the logo at 28dp in the middle, and its name under it (12.5 on 16, semibold, `text2`, as many lines as it needs).
- Logos are copied from the brands' own marks (simple-icons paths) as vector drawables, never redrawn or recoloured: WhatsApp green `#25D366`, Telegram blue `#26A5E4` with its white plane, YouTube red `#FF0000` with its white play mark, Facebook blue `#0866FF` with its white f.
- GitHub's mark is one colour by its own rules: near-black in light, white in dark. It is the only logo tinted at runtime, with the page's text ink.
- The WhatsApp channel is WhatsApp's mark with a small green broadcast badge on its lower corner, ringed in the tile colour.
- The app's own website is the one mark that is ours: the outline globe in the accent ink.
- The button rule still holds: the label names the destination and nothing else. What is there goes in the line above the grid, which is made from the links shown (`communityLine`), so it never promises one that is not there: today "Ask other members or read the code."
- The whole cell takes the tap, and the tile shows the press.
- Each link leaves the app and fails in silence, like every other control on the page. A link with no address yet is left out, and the block is not drawn when it has none.
<!-- /feature:inapp.about -->
