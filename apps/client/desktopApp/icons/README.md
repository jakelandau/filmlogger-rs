# Desktop icons

- `filmlogger.ico` — copied unchanged from
  [`jakelandau/FilmLoggerDotNET`](https://github.com/jakelandau/FilmLoggerDotNET/blob/main/FilmLoggerDotNET/Assets/icon.ico)
  (`FilmLoggerDotNET/Assets/icon.ico`). It contains 16, 32, 48, 64, 128, and
  256 px Windows icon frames.
- `../src/main/resources/icons/filmlogger-windows.png` — the 256 px frame with
  its transparency intact, used for the runtime window/taskbar icon on Windows.
- `../src/main/resources/icons/filmlogger-linux.png` — the same reel on a white
  rounded-square plate, because GNOME/KDE/COSMIC panels are usually dark and a
  black transparent icon would nearly disappear. This is also the runtime
  window icon and the source for the `ca.jakelandau.filmlogger` icon installed
  by the Flatpak manifest and the jpackage app image.

The Android launcher icon already has its own white adaptive-icon background in
`androidApp/src/main/res`.
