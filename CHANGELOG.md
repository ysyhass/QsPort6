# QSPort6 Changelog

## v4.5.2

### Notification panel (first stage of the One UI 6 port)
- Time and date use the One UI 6 style: same 16sp regular Samsung font
- Notification card spacing and grouped-card corners use One UI 6 values
- One UI 6 style footer: Notification settings on the left, a Clear pill on the right
- App name, time, title and body text in notifications use One UI 6 sizes
- Round notification icons

### Added
- The tile editor and volume panel settle in with a soft animation
- A notification when a new version is found (checked only when you open the app)
- The app shows the changelog of the installed version, or of the new one when an update is available

### Fixed
- Notification settings and Clear buttons now look like One UI 6: gear icon before Notification settings, a small outlined Clear pill, 12sp text (One UI 9 builds them in the shelf, not the footer)
- Android blur not working in the tile editor (phones without Android window blur get a plain blur)
- Swiping up on a tile or card closing the whole shade (idk Claude hasn't fixed this yet)

Older versions: [OldChangelog.md](OldChangelog.md)
