# QSPort6 Old Changelog

## v4.5.6

### Fixed
- Power menu icons show a squircle: the coloured circle inside each icon is removed so it no longer covers the squircle

## v4.5.5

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

## v4.5.3

### Changed
- The quick settings panel and the tile editor are always dark, whatever the system theme is. The panel has its own colors and only uses the dark color of the notification cards

### Added
- One UI icons replace System UI icons that have a matching one; the rest keep the normal Samsung icons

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

## v4.5.1

### Added
- App switch to use Android blur instead of Samsung blur for quick settings, notifications and the tile editor

### Changed
- The tile editor uses the same Samsung blur as the quick settings panel

## v4.5.0

### Added
- Landscape layout for the editor
- The editor lists every available System UI and app tile, and adding one puts it on the panel
- One UI 6 volume panel colors and sizes

### Fixed
- Buttons disappearing after being moved in the tile editor

- The edit button on the quick settings panel now closes the shade and opens the One UI 6 style editor
- The editor is one full-screen blur with a divider between active and available buttons
- Available buttons are shown in two rows, and buttons are the same size as on the panel

### Changed
- The tile editor is now a port of the One UI 6 button editor: paged active grid, Available buttons sheet, Reset / Done, touch and hold to drag buttons between positions, pages and areas
- Blurred translucent background like the original editor
- Reset only resets the button order, not the grid size

### Added
- Button grid pill in the editor to change columns and rows

### Changed in the app
- The editor card now explains that the editor opens from the pencil button


## v4.4.3

### Added
- App icon

### Changed
- The panel only scrolls in landscape. In portrait, spacing tightens so the chosen number of rows fits
- Landscape: edit, power and settings buttons sit to the right of the battery icons

### Fixed
- Tile pages sometimes showing only two columns
- Carrier name and battery icons cut off in landscape
- Tile rows stuck at 2 regardless of the tile editor setting

- 4 tile rows now scroll in portrait instead of being squeezed
- The top buttons fade out while scrolled cards reach them

### Wide tiles
- Tap the icon to toggle, tap the rest of the tile to open its menu (toggles if it has none), long press anywhere for the menu

## v4.4.2

### Changed
- Notification panel time is slightly bigger than the date

### Fixed
- Landscape quick settings panel only covering the middle of the screen

## v4.4.1

### Added
- Update check in the app: shows when a newer GitHub release is available and links to it

## v4.4

### Added
- Landscape layout for the quick settings panel, following One UI 6: four wide tiles in one row, one row of 7 small tiles,
  and the brightness slider beside Eye comfort shield and Dark mode
- The quick settings panel scrolls vertically in portrait and landscape
- Device control and Media output buttons below the brightness slider on the notification panel

### Changed
- Notification panel time is now the same size as the date
- The three top icons line up with the right edge of the cards
- Quick settings brightness slider is thinner, matched to the notification panel and then made slightly thicker

### Fixed
- 5 columns cutting off the last column on narrow screens
- 4 rows cutting off the bottom cards (the panel now scrolls)

## v4.32

### Added
- Tile editor: customize the small tiles card from the app (drag to reorder, show/hide tiles, columns 3-5, rows per page 2-4). It has
  a live preview and saves instantly; the open quick settings panel rebuilds live. Stands in for One UI 6's editor, which is not available
- Module status card in the app: shows whether the module is active in System UI and how many tiles it synced

### Changed
- Main screen of the app redesigned: new layout, texts and style, with a shortcut to the tile editor
- App name is now "QSPort6" everywhere (app, screens, README, changelog, module description)
- Brightness slider on the quick settings panel is now SystemUI's own notification-panel brightness bar (Samsung's rounded
  slider, Samsung icons and the dots menu that opens the brightness detail) instead of a module-drawn slider
- Icons inside the wide tiles' icon circles are a bit bigger
- README updated

### Fixed
- Eye comfort shield and Dark mode toggles missing below the brightness slider: the stock brightness bar was given wrap-content height
  and filled the whole card. It now has the fixed height it has in the notification panel
- Eye comfort shield / Dark mode toggles on the brightness card: the row is now filled (no gap to the right of Dark mode)
  and the Eye comfort shield label is no longer cut off. The two toggles share the row in proportion to their label width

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
