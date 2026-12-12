# QsPort6 Changelog

## v4.31

### Fixed
- SmartThings / Device control wide tile crashing System UI when pressed or long pressed. Wide and mini tiles now
  forward taps and long presses to a hidden stock tile view (a LaunchableView), like SystemUI's own tiles
- Wi-Fi wide tile long press toggling Wi-Fi instead of opening its menu (same change as above)
- Brightness slider on the quick settings panel used an AOSP icon, now uses Samsung's sun (`ic_brightness2`)
- Edit, power and settings buttons on the quick settings panel did nothing. They now call the same actions as the stock
  panel (`launchEditMode`, `launchPowerMenu`, `launchSettings`). Edit mode shows the stock Compose panel until the shade closes
- Swipe up on the quick settings panel closed the whole shade, it now goes back to the notification panel (separate mode)

### Changed
- README rewritten (it was outdated)

## v4.30

### Added
- Initial release. Dont ask me why its already on fourth major version.

### Improved
- Padding because it looked weird

### Fixed
- Fixed icons using AOSP icons instead of Samsung's
