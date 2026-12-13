# Production Quality Check (`08_Quality_Check.md`)

- **Project:** `Clean Filing`
- **Package Directory:** `APP_VIDEO/`
- **Checked Date:** `2026-11-30`
- **Automated Validator Result:** `PASS` (`0 FAIL` — verified via `validate_package.py`)

---

## 1. Local Package Readiness Checklist

| Check | Status | Details / Evidence |
| --- | --- | --- |
| Creative Brief agreed (`00_Creative_Brief.md`) | `PASS` | `Status: AGREED` (`Rev 2`), matched in `scene-manifest.json` (`scenario-driven`, `problem-solution`) |
| Downstream alignment with Creative Brief (no generic drift & exclusions respected) | `PASS` | Uses `"Be the calm one"` (`Alex` vs `Sam`) shared-moment arc across all 5 user scenarios; excludes OAuth/dev setup & personal data |
| Storyboard approval recorded (`APPROVED`) | `PASS` | Both `02_Storyboard.md` and `scene-manifest.json` record `APPROVED` (`Rev 2`, `User`, `2026-11-30`) |
| Production status file synced (`PRODUCTION_STATUS.md`) | `PASS` | Reflects Stage 9 completion and full `10` PNG + `4` MP4 reusable inventory |
| Factual accuracy matches verified app behavior | `PASS` | Labels, drawers, Quick Note reset, Temporary subdrawer, and PIN/CFENC1 locking verified against source & live `Pixel_9a`/Chrome runs |
| Scene count (10–14) & total timing (165–195s) | `PASS` | `12` scenes, `180s` total (`12s`–`17s` per scene) |
| Narration word count (330–390 words) | `PASS` | `348` spoken words across `S01`–`S12` (`~116 WPM`, professional male English profile) |
| All screenshots & stills present & valid PNGs | `PASS` | All `10` PNGs (`S02`–`S11`, including 4 recording stills) verified by Pillow and visually inspected via `read_file` |
| Screen recordings present & verified start/end | `PASS` | All `4` MP4 clips (`S03`, `S05`, `S07`, `S08`) verified non-empty with valid `ftyp` MP4 headers |
| Portrait 9:16 PPTX (`7.5 × 13.333 in` / `1080 × 1920`) | `PASS` | `05_Presentation.pptx` built cleanly (`12` slides, `6858000 × 12191695` EMU, portrait `true`) |
| Speaker notes clean (spoken script only, no cues) | `PASS` | All `12` slides have non-empty spoken scripts matching `06_Narration.md`, `0` stage-cue leaks |
| Slide visual render check | `NOT_TESTED` | LibreOffice/PowerPoint slide-to-image rendering not run on this machine; source images inspected prior to embedding |
| Privacy & demo data hygiene (no secrets/personal info) | `PASS` | Isolated `Pixel_9a` (`pm clear`, clean `9:30` demo bar, `Local Only`), fictional docs (`Alex Rivera`, `BrewPro`, `Maya & Sam`), demo PIN `4289`, `0` secret matches |

---

## 2. Google Vids Import & Export Verification (Manual / External)

| Check | Status | Details / Notes |
| --- | --- | --- |
| Drive upload & Google Slides conversion | `NOT_TESTED` | Pending manual upload of `05_Presentation.pptx` and `04_Screen_Recordings/*.mp4` to Google Drive |
| Portrait 9:16 preserved inside Google Vids | `NOT_TESTED` | Verify **File → Video size → Vertical (`9:16`)** in user's Google account; follow stop/fallback note in `07_Google_Vids_Instructions.md` if unavailable |
| Recording placeholders replaced with MP4 clips | `NOT_TESTED` | Swap still frames in `S03`, `S05`, `S07`, and `S08` with matching `.mp4` files inside Google Vids |
| Voiceover, music balance & captions verified | `NOT_TESTED` | Generate professional male English voiceover (or upload narration), add `10–15%` subtle instrumental music, review captions |
| Final `1080 × 1920` MP4 exported & watched end-to-end | `NOT_TESTED` | Not claimed until exported in Google Vids and reviewed end-to-end |

---

## 3. Missing Assets & Import Risks
- **Missing local assets:** None (`10` PNGs and `4` MP4s captured cleanly; iOS live runtime capture unavailable on Windows and excluded from runtime claims).
- **Import risks:** Personal/Workspace Google Vids plans vary on **Vertical (`9:16`)** export and `Convert Slides` support; `Plus Jakarta Sans` should be checked inside Google Slides after Drive import in case Google Slides substitutes a sans-serif fallback.

## 4. Exact Output Paths & Next Manual Steps
- Status Tracker: `APP_VIDEO/PRODUCTION_STATUS.md`
- Creative Brief: `APP_VIDEO/00_Creative_Brief.md`
- Analysis: `APP_VIDEO/01_App_Analysis.md`
- Storyboard: `APP_VIDEO/02_Storyboard.md`
- Presentation: `APP_VIDEO/05_Presentation.pptx`
- Narration Sheet: `APP_VIDEO/06_Narration.md`
- Google Vids Handoff: `APP_VIDEO/07_Google_Vids_Instructions.md`
- Scene Manifest: `APP_VIDEO/scene-manifest.json`
- Next step: Follow `APP_VIDEO/07_Google_Vids_Instructions.md` to upload `05_Presentation.pptx` and `04_Screen_Recordings/*.mp4`, convert to Google Slides & Google Vids (`9:16`), swap the 4 MP4 clips, add the professional male English voiceover + subtle music, and export `1080 × 1920` MP4.
