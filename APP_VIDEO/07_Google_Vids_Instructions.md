# Google Vids Production Guide (`07_Google_Vids_Instructions.md`)

- **Application:** `Clean Filing`
- **Creative Brief:** `00_Creative_Brief.md` (`Revision 2` — *Be the calm one beside the scramble*)
- **Target Output:** Portrait **`9:16` (`1080 × 1920` MP4)** · **`180s` (`3:00`)**
- **Audio:** **Professional male English AI voiceover** (`348` words) + **subtle warm-modern instrumental music** (`10–15%` / `-22 dB`)

> Note: Google Vids capabilities (Portrait `9:16` project support, `Convert Slides`, and AI voiceover availability) vary across Google Workspace and personal Google accounts. Follow the checks below in order rather than assuming every step activates automatically.

---

## Step 1 — Upload Package Assets to Google Drive
1. Create a folder in Google Drive (e.g., `Clean Filing - App Video v1`).
2. Upload:
   - `APP_VIDEO/05_Presentation.pptx`
   - All 4 screen recordings from `APP_VIDEO/04_Screen_Recordings/`:
     - `S03_scan_receipt.mp4`
     - `S05_share_temp_invite.mp4`
     - `S07_quick_note_lock.mp4`
     - `S08_locked_passport_pin.mp4`

---

## Step 2 — Save `.pptx` as Google Slides (Verify Portrait Geometry)
1. Double-click `05_Presentation.pptx` in Google Drive to open it in **Google Slides**.
2. Open **File → Page setup** and confirm it stayed **Custom `7.5 × 13.33` inches (`9:16` Portrait)**.
3. Verify typography and bottom Speaker Notes (`12` slides, spoken script only).
4. Click **File → Save as Google Slides** so Google Vids can convert the native Slides deck cleanly.

---

## Step 3 — Convert into Google Vids (Portrait `9:16`)
1. From the saved Google Slides file, choose **File → Convert to video** (or open [vids.google.com](https://vids.google.com) / `vids.new` and choose **File → Convert Slides**).
2. Select all `12` scenes and choose **Replace with speaker notes** / **Import speaker notes** if prompted.
3. Immediately confirm or change aspect ratio via **File → Video size → Vertical (`9:16`) → Apply**.
   - **Important check:** If your Google account does **not** yet support **Vertical (`9:16`)** export or shows cropping, **stop before exporting landscape** — either switch to a `9:16`-capable video editor (e.g., CapCut Desktop / Clipchamp / DaVinci Resolve using the PNGs in `03_Screenshots/`, MP4s in `04_Screen_Recordings/`, and scripts in `06_Narration.md`) or explicitly decide to produce a separate `16:9` widescreen cut.
   - **Manual Vids fallback (if `Convert Slides` is unavailable):** Create a blank **Vertical (`9:16`)** project in Google Vids with `12` scenes, drop in the title text cards (`S01`, `S12`), screenshots from `03_Screenshots/`, and clips from `04_Screen_Recordings/`, then paste the `Spoken Script` lines from `06_Narration.md`.

---

## Step 4 — Replace the 4 Recording Placeholders with MP4 Clips
Each `recording_placeholder` slide carries a genuine still PNG frame (`*_still.png`) to preview alignment. Swap those 4 stills for the real MP4 clips from Google Drive:

| Scene | Remove Still Frame Placeholder | Insert MP4 Clip | Playback Alignment Note |
| --- | --- | --- | --- |
| `S03` | `S03_scan_receipt_still.png` | `S03_scan_receipt.mp4` | Align tap on `File to Cabinet 🗄️` with end of spoken line |
| `S05` | `S05_share_temp_invite_still.png` | `S05_share_temp_invite.mp4` | Highlight incoming invite & amber `Mark as Temporary` toggle |
| `S07` | `S07_quick_note_lock_still.png` | `S07_quick_note_lock.mp4` | Keep empty Quick Note start + 4-digit PIN lock setup visible |
| `S08` | `S08_locked_passport_pin_still.png` | `S08_locked_passport_pin.mp4` | Emphasize offline airplane mode unlock with PIN |

Keep every phone/desktop capture scaled proportionally (never stretch or crop navigation bars/drawers).

---

## Step 5 — Voiceover, Music & Captions
1. **Voiceover:** Open the **Script / Voiceover** panel in Google Vids and generate a **professional male English AI voiceover** (calm, warm, unhurried pace matching ~116 WPM) for each scene's Speaker Notes — or record/upload narration cleanly using `APP_VIDEO/06_Narration.md`.
2. **Timing:** Adjust each scene's duration (`12s`–`17s`, total `180s`) so there is a short breathing beat before major transitions (`0.5s` after `S01`, calm `1s` pause after `S09`).
3. **Background Music:** Add a subtle licensed modern-warm instrumental track and lower its track volume to **~10–15%** (approx. `-22 dB`) so narration remains crystal clear throughout.
4. **Captions:** Enable/preview closed captions and verify caption placement sits in the bottom safe zone without obscuring key cabinet buttons.

---

## Step 6 — Optional Gemini Steering Prompt (If Available in Google Vids)
If your account has Gemini assistance in Google Vids, you can paste this brief prompt when refining timing or transitions:

> *"Keep a calm, grounded, reassuring tone contrasting everyday digital frustration (`Alex`) with effortless organization (`Sam`) in Clean Filing. Keep vertical 9:16 mobile UI captures sharp, clean, and uncropped; use restrained transitions, subtle warm instrumental music at 10–15% under professional male English narration, and never crowd slides with extra bullet text."*

---

## Step 7 — Final Export & Watch-Through
1. Click **File → Export → MP4 (`1080 × 1920`)** (or highest available Vertical `9:16` resolution).
2. Watch the full ~`3:00` exported MP4 end-to-end (checking audio mix, MP4 clip smoothness in `S03`/`S05`/`S07`/`S08`, and readable titles/captions) before sharing or publishing.
