# QSPort6 Changelog

## v4.5.7

### Fixed
- Dark mode tile could slide out of the brightness card and clicks on its empty space toggled Eye comfort shield
- Unsupported One UI messages now name the supported versions (One UI 7, 8 and 9) and the detected version.

### Added
- A setting, Long press menu when collapsed, in the app. It is off by default and does not work yet (see Not yet fixed).
 
### Repository
- Signing key files (*.jks, *.keystore, keystore.base64) are now ignored by git. Build output in xposed-api/build is no longer tracked.
 
### Not yet fixed
- Long press on the Wi-Fi wide tile in quick settings does not open its menu. A test build disconnected Wi-Fi instead. The latest fix has not been tested on a device.
- The Long press menu when collapsed switch does nothing yet. The notification-panel tiles still open their Wi-Fi menu with the switch off.
- A Wi-Fi tile in the grid could disconnect on long press in a test build. The stock listener was restored; not tested on a device.
 
Older versions: [OldChangelog.md](OldChangelog.md)
