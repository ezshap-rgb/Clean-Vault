# Application Analysis (`01_App_Analysis.md`)

- **Project Name:** `Clean Filing` (repository: `Clean Vault`; Android `applicationId`: `com.cleanvault.app`)
- **Platform(s):** `Android` (Jetpack Compose / Material 3, `minSdk 26`, `targetSdk 35`) · `iOS` (`CleanFiling`, SwiftUI, iOS `16.0+`) · `Desktop / Web` (`index.html` + `sw.js` PWA)
- **Version / Build:** Android `versionName 1.2.2` (`versionCode 8`, fresh debug APK `CleanFiling.apk` built from commit `576a919` + local Locked Files & PIN-gating updates) · iOS `1.0.0` (`com.cleanfiling.app`) · Web PWA `clean-filing-v15`
- **Analysis Date:** `2026-11-30`
- **Runtime Verification Environment:** `Isolated Android Emulator (Pixel_9a / emulator-5554) & Clean Headless Chrome (1080×1920) on Windows; iOS Source-only (Xcode unavailable on Windows)`

---

## 1. Audience & Problem Statement
- **Primary Audience:** Everyday smartphone and computer users, couples, and families who need one calm place to file important paperwork, receipts, notes, and sensitive documents without wrestling with deep cloud folder trees.
- **Problem Solved:** Important documents (insurance cards, receipts, warranties, event invitations, gate codes, and passports) end up scattered across camera rolls, WhatsApp/chat threads, email attachments, and Downloads folders—either impossible to find when needed or sitting unprotected in cloud storage.
- **Value Proposition (1–2 sentences):** Clean Filing turns document organization into an intuitive 3D tactile filing cabinet with dedicated drawers for incoming scans, pinned Essentials, Temporary items, and PIN-encrypted Locked files. It works offline-first out of the box and optionally syncs privately across Android, iOS, and Desktop via Personal or Partner-Shared Google Drive.

---

## 2. Verified Capability Matrix

| Feature / Workflow | Verification Status | Evidence Source | Notes / Constraints |
| --- | --- | --- | --- |
| Tactile 3D Cabinet Home (`IN`, `📌 ESSENTIALS`, `FILES` + bottom-left `Temporary Files` & bottom-right `Locked Files` subdrawers) | `Runtime-verified (Android) · Source-only (iOS)` | `Pixel_9a` (`S02_home_cabinet.png`), `MainActivity.kt`, `HomeView.swift` | Identical claymorphic purple casing and neon-amber drawer handles verified live on Android |
| Multi-source Intake (ML Kit Document Scanner `PDF`/`JPG`, Camera Photo `📷`, File Picker `📁`, Quick Note `📝`, Android Share Intent) | `Runtime-verified (File Picker & Quick Note on Android) · Source-only (Camera/ML Kit & iOS)` | `Pixel_9a` (`S03`, `S05`, `S07`), `MainActivity.kt`, `AndroidManifest.xml`, `FileIntakeView.swift`, `index.html` | File Picker PDF/PNG intake & clean empty Quick Note verified live; ML Kit live camera skipped on emulator |
| Drawer Tagging, Search & Mutually Exclusive Filter Pills (`Pinned`, `Temporary`, `Locked`) | `Runtime-verified (Android & Desktop Web) · Source-only (iOS)` | `Pixel_9a` (`S04`, `S06`), Chrome (`S10`), `MainActivity.kt`, `CabinetView.swift`, `index.html` | Instant `"coffee"` search & `Temporary`/`Locked` filters verified live |
| Client-Side Locked Files Encryption (`CFENC1`, 4-digit PIN, `PBKDF2-HMAC-SHA256` 100k rounds + `AES-256-GCM`) | `Runtime-verified (Android & Crypto test) · Source-only (iOS)` | `Pixel_9a` (`S07`, `S08`, `S09`), Node `CFENC1` test, `LockCrypto.kt`, `LockCrypto.swift`, `index.html` | PIN creation (`4289`), airplane-mode offline unlock, and PIN-gated library actions verified live on Android |
| Local-First Storage, Trash/Restore & Optional Personal / Partner-Shared Google Drive Sync | `Runtime-verified (Local Only Offline Mode) · Source-only (Live OAuth Drive Sync)` | `Pixel_9a` (`S11_settings_backup.png`), Chrome (`S10`), `MainActivity.kt`, `VaultRepository.kt`, `FilingRepository.swift` | Offline `"Local Only"` verified live with zero Google account; live Drive OAuth kept out of demo sandbox |
| Bilingual English (LTR) & Hebrew (RTL) UI | `Source-only (Toggle button verified visible)` | `S02`/`S10`/`S11`, `MainActivity.kt`, `AppStrings.swift`, `index.html` | English UI captured; instant toggle visible in header & Settings |

---

## 3. Navigation & Core Beginner Workflows
1. **Top-level navigation (Home Cabinet):**
   - Header: Clean Filing title/icon + Settings gear (`⚙️` / `"Settings & Cloud Backup"`)
   - Top Drawer: `"IN"` (`"Scan & File"`)
   - Middle Drawer: `"📌 ESSENTIALS"` (`"<N> pinned files"`)
   - Bottom Drawer: `"FILES"` (`"<N> documents"`) with bottom-left hourglass subdrawer (`"Temporary Files"`) and bottom-right lock subdrawer (`"Locked Files"`)
2. **Workflow A (`Scan, Import, or Save a Quick Note`):** Tap `"IN"` -> choose `PDF` / `JPG` and `"Scan Document"`, or tap `📷` Quick Photo, `📁` Choose File, or `📝` Quick Note -> enter Document Name & Labels/Tags -> toggle `"Pin to Essentials"`, `"Mark as Temporary"`, and/or `"Lock with 4-Digit PIN"` -> tap `"File to Cabinet 🗄️"`.
3. **Workflow B (`Find Any Document Fast`):** Open `"FILES"` (`"File Cabinet"`) to search by name or tag (`"Search documents, tags..."`), filter with Pinned / Temporary / Locked pills, or jump straight into `"📌 ESSENTIALS"`, `"Temporary Files"`, or `"Locked Files"`.
4. **Workflow C (`Protect & Access Locked Files`):** Tap Lock on a card or enable `"Lock with 4-Digit PIN"` on intake -> set/enter a 4-digit PIN -> file is encrypted with `CFENC1` AES-256-GCM locally and on Drive; any library quick action (Open, Download, Share, Edit, Lock/Unlock, Delete) prompts for the 4-digit PIN.
5. **Workflow D (`Offline-Only or Google Drive Sync`):** Open Settings (`⚙️`) -> keep Local Only (offline) or connect Google Drive (`Clean Filing` folder) and optionally share access with a partner's Gmail.

---

## 4. Exact UI Terminology Glossary

| Concept | Exact On-Screen Label | Location / Screen |
| --- | --- | --- |
| Intake drawer | `"IN"` / `"Scan & File"` | Home cabinet top drawer |
| Pinned drawer | `"📌 ESSENTIALS"` | Home cabinet middle drawer |
| Library drawer | `"FILES"` / `"File Cabinet"` | Home cabinet bottom drawer & library header |
| Temporary subdrawer | `"Temporary Files"` (hourglass icon) | Home bottom-left miniature drawer |
| Locked subdrawer | `"Locked Files"` (lock icon) | Home bottom-right miniature drawer |
| Scan action & toggle | `"PDF"` \| `"JPG"` · `"Scan Document"` | `File` (IN screen) |
| Intake toggles | `"Pin to Essentials"` · `"Mark as Temporary"` · `"Lock with 4-Digit PIN"` | `File` intake form |
| Primary save action | `"File to Cabinet 🗄️"` | `File` intake form |
| Search & Trash | `"Search documents, tags..."` · `"Move to Trash"` | `File Cabinet` / delete dialog |
| Cloud & PIN settings | `"Settings & Cloud Backup"` | Settings sheet (`⚙️`) |

---

## 5. Visual Branding & Assets
- **App Icon / Logo Path:** `icon.png` (`1024×1024`), `icon-512.png`, `icon-192.png`
- **Primary Background Hex (Mobile Claymorphic Light):** `#F4F2FA` (`ClayAppBg`)
- **Surface Hex:** `#FFFFFF` (`CardWhite`) / `#EDE9F6` (`ClayPageBg` / `SurfaceRaised`)
- **Brand Accent / Cabinet Purple Hex:** `#A855F7` → `#7C3AED` → `#6D28D9` (deep slot `#4C1D95`)
- **Subdrawer / State Accent Hex:** Neon Amber Handle `#FFF3BF` → `#FFB703` → `#FB8500` · Lock Blue `#2563EB` (`#EFF6FF` bg) · Red Pin `#EF4444` · Emerald `#10B981`
- **Desktop / Web Dark Palette (`index.html`):** Base `#070913`, Surface `#0E1324` / `#101530`, Gradient `#5C4FEE` → `#A816DF` → `#F50ACE`
- **Text Primary / Muted Hex (Mobile):** `#1E1B4B` / `#64748B`
- **Typography Style:** `Plus Jakarta Sans` (`Heebo` for Hebrew RTL)

---

## 6. Fictional Demo Data & Privacy Plan
- **Test Profile / Sandbox:** Isolated Android emulator (`Pixel_9a` or `Pixel_6`) running in `"Local Only"` offline mode, notifications silenced, demo-only browser profile for Web (`index.html`) without personal Drive credentials.
- **Fictional Sample Data:**
  - `"Car Insurance Policy 2026"` (Tags: `auto, essential` · Pinned 📌)
  - `"Maya & Sam Wedding Invite"` (Tags: `event, weekend` · Temporary ⏳)
  - `"Home Wi-Fi & Gate Code"` (Quick Note 📝: `"SSID: MapleHome-5G / Gate: #4821"`)
  - `"Passport Scan - Alex Rivera"` (Tags: `travel, id` · Locked 🔒 + Pinned 📌, demo PIN `4289`)
  - `"Coffee Maker Receipt"` (Tags: `kitchen, warranty` · Library)
- **Sensitive Surfaces to Avoid / Hide:** Personal Google accounts/Gmail addresses, partner emails, OAuth tokens, real local paths, device notifications.

---

## 7. Known Limitations & Capture Blockers
- **`python-pptx` not installed:** Python package check returned `{'pptx': False, 'PIL': True}`. User approval is required before running `pip install python-pptx` in Stage 7.
- **iOS Capture Unavailable on Windows:** `CleanFiling-iOS` requires macOS / Xcode and cannot be built or screen-captured on this Windows machine (Android emulator + Desktop/Web PWA can be captured directly).
- **Camera / Cloud Auth on Emulator:** ML Kit live camera capture on an emulator uses a virtual scene, so Stage 6 demos should pair imported sample PDFs/images and Quick Notes cleanly; Google Drive live OAuth sync should avoid exposing real user accounts during recording.

---

## 8. Candidate Creative Directions (Seeding Stage 2 Discussion)
- **Direction 1 — Problem-Solution + Real-Life Scenarios (*Recommended*):** Open on the relatable chaos of searching camera rolls and chat threads for a receipt, wedding invitation, or passport scan; show how Clean Filing's 3-drawer metaphor (`IN`, `Essentials`, `Files`) plus `Temporary` and PIN-locked subdrawers brings instant order offline or across devices.
- **Direction 2 — Day-in-the-Life ("Four Everyday Moments"):** Follow four crisp real-world scenarios—saving an appliance receipt, stashing a temporary event invite, writing a quick gate-code note, and encrypting an ID with a 4-digit PIN—highlighting calm, zero-friction daily use.
- **Direction 3 — Vision-Driven ("A Real Filing Cabinet, Reimagined"):** Lead with why digital storage shouldn't feel like endless nested folders, showcasing the tactile purple 3D drawers, local-first privacy, and seamless Google Drive encryption across phone and desktop.
