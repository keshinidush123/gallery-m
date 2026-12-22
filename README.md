# Gallery (Offline Android Gallery)

A fast, privacy-first, offline Android photo and video gallery built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room + FTS4**, **Coil**, **Media3/ExoPlayer**, **WorkManager**, and **BiometricPrompt + Keystore AES-256-GCM** encryption.

## Features
- **Pictures**: Chronological photo/video grid (3 columns default, pinch-to-zoom 2–6 columns persisted in DataStore), sticky date headers (`Today`, `Yesterday`, `d MMMM yyyy`), right-edge fast date scrubber, horizontal album filter chips, and multi-select toolbar (`Create`, `Share`, `Delete`, `More`).
- **Albums**: Smart albums (`Camera`, `Screenshots`, `Videos`, `Downloads`, `Favourites`, `Recent`, `WhatsApp Images`), device folders, custom albums (create/rename/delete), grid/list toggle, sorting, and an 8-icon floating Quick Actions sheet.
- **Collections**: Featured *On this day* memory banner and auto-grouped smart categories (*People & portraits*, *Places*, *Things & scenes*, *Documents*, *Screenshots*).
- **Menu**: Offline privacy badge, storage usage bar breakdown, Private album, Recycle bin, Studio, Search, Settings, and About.
- **Full-Screen Viewer**: Dark immersive pager, pinch (1×–5×) and double-tap zoom, vertical swipe-down dismiss, Media3 ExoPlayer inline video controls (play/pause, seek, mute, loop, 0.5×–2× speed), thumbnail filmstrip, and EXIF details sheet with Maps link.
- **Long-Press Context Menu (14 Actions)**: Details, Copy to clipboard, Copy to album, Move to album, Add to shared album (local), Favourite toggle, Add tag, Edit date and time, Edit location, Set as wallpaper, Move to Secure Folder, Move to private album, Print, Open in other window.
- **Photo Editor & AI Eraser**: Crop/rotate/straighten/flip, 12 LUT-style filter presets with strength slider, 7 fine adjustments (brightness, contrast, saturation, warmth, vignette, highlights, shadows), draw & text overlays, and an offline **AI Eraser** mode using on-device onion-peel + Laplace diffusion inpainting with undo/redo.
- **Create Studio**: Collage maker (8 layouts, spacing, corners, background swatches), animated GIF89a exporter, Ken-Burns H.264 MP4 movie exporter (`MediaCodec` + `MediaMuxer`), and multi-page PDF exporter (`PdfDocument`).
- **Private Album / Secure Folder**: PBKDF2-HMAC-SHA256 PIN lock + `BiometricPrompt`, AES-256-GCM encryption via Android Keystore, `FLAG_SECURE` screenshot blocking, and 60s background auto-lock.
- **Recycle Bin**: Soft-deleted items stay restorable with a countdown banner and daily WorkManager auto-purge.
- **Search**: Live search over filenames, albums, tags, locations, and Room FTS4 index with media type filters.

## Architecture
- `data/` — MediaStore source (`MediaStoreDataSource`, `MediaPagingSource`), Room DB (`GalleryDatabase`, `GalleryDao`), DataStore (`GalleryPreferences`), `PrivateVaultManager`, `ImageEditorEngine`, `MediaExportEngine`, `GalleryWorkers`, `GalleryRepository`.
- `domain/` — Immutable domain models, enums, and `UiState`.
- `di/` — Lightweight manual dependency injection container (`AppContainer`).
- `ui/` — Compose Material 3 screens (`pictures`, `albums`, `collections`, `menu`, `viewer`, `editor`, `create`, `privatealbum`, `trash`, `search`, `settings`, `components`, `theme`).

## Build
```bash
./gradlew assembleDebug
```
No API keys, cloud accounts, or network permissions are required.
