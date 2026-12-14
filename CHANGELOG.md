# QSPort6 Changelog

## Unreleased

### Fixed
- Configuration provider only answers this app and System UI
- Card header text uses the System UI resource package, so its sizes apply
- Power menu colours are cached per icon, and the tile list is published off the main thread
- Release signing keys are no longer tracked by git

## v4.5.4

### Added
- Power menu: One UI 6 squircle icons tinted per action, and One UI 6 sizes for the side button settings pill
- Power menu squircles are 56dp inside the 70dp icon box

### Known issues
- Power menu icons may still show as circles on One UI 9. The squircle is only the background, so the icon glyph circle can cover it.

Older versions: [OldChangelog.md](OldChangelog.md)
