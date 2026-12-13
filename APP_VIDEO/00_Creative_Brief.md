# Creative Brief (`00_Creative_Brief.md`)

- **Application:** `Clean Filing`
- **Discovery Reference:** `01_App_Analysis.md`
- **Status:** `AGREED`
- **Revision:** `2`
- **Date:** `2026-11-30`

> Authoritative Creative Input: Storyboard development, narration writing, capture scenarios, slide design, and Google Vids instructions must follow this Creative Brief. Never silently revert to a generic feature-by-feature walkthrough.

---

## 1. Core Message, Motivation & Unique Value
- **Core Message (1–2 sentences):** Clean Filing isn't just theoretical organization—it makes you the calm, relaxed person sitting right next to the person frustrated and lost in camera rolls, chats, and loose paper. File scans, invitations, security codes, passports, and bank PDFs once in a tactile 3D cabinet and stay effortlessly ready offline or across devices.
- **Original Motivation ("Why it exists"):** Everyday paperwork doesn't fail because people lack storage—it fails because receipts sit in Photos by date, invitations vanish in WhatsApp threads, security codes live on loose paper, and sensitive bank or passport files sit unlocked on phones and computers.
- **Unique Value Proposition:** Instead of nesting folders, Clean Filing organizes documents the way people think—`IN`, `📌 ESSENTIALS`, `FILES`, bottom-left `Temporary Files` (`⏳`), and bottom-right PIN-encrypted `Locked Files` (`🔒`)—combining effortless one-tap intake (Scan, Share straight to the app, Quick Note) with true client-side `CFENC1` AES-256-GCM protection across mobile and desktop.

---

## 2. Audience, Frustrations & Real-Life Scenarios
- **Target Audience:** Everyday individuals, travelers, and families who want an effortless, privacy-respecting habit for storing bills, warranties, event invites, security codes, passports, and financial papers without cloud folder fatigue.
- **Problems & Frustrations Solved:**
  - Scrolling through WhatsApp trying to remember who sent an invitation or attachment
  - Hunting through Google Photos trying to guess what date a warranty or receipt was photographed
  - Scribbling passwords and gate/security codes onto scrap paper that gets lost
  - Leaving bank statements and IDs unlocked on laptops or exposed in plain cloud folders
  - Needing passport numbers mid-flight with zero cellular connection
- **Real-Life Usage Scenarios ("One Scene, One Shared Moment, Two People — Alex vs. Sam"):**
  Instead of cluttered split-screen video, every scenario opens on the same shared moment for two people (**Alex** without Clean Filing vs. **Sam** with Clean Filing), highlighting how brief, calm, and safe Sam's flow is in contrast to Alex's friction:
  1. **Receipt & Future Warranty Check:** Receiving a checkout receipt (`PDF` scan in `IN`) vs. pocketing paper; months later finding the coffee maker warranty in `File Cabinet` search vs. endless scrolling through Google Photos dates.
  2. **Wedding Invitation Shared Straight to App:** Receiving the wedding invite together; Alex leaves it in chat and scrolls WhatsApp on wedding day, while Sam shares straight into Clean Filing with `Mark as Temporary` and opens the bottom-left hourglass subdrawer (`Temporary Files`).
  3. **Security & Gate Codes:** Scribbling a security code on scrap paper vs. typing into a fresh `Quick Note` (`📝`) and locking it with a 4-digit PIN.
  4. **Passport Info on a Plane (Offline):** Needing passport details offline mid-flight; Sam opens the bottom-right lock subdrawer (`Locked Files`), enters a 4-digit PIN, and views the encrypted scan with zero signal—with PIN checks guarding Open, Download, Share, Edit, Unlock, and Delete.
  5. **Bank Statements on Computer:** Bank papers sitting unlocked on Alex's laptop vs. Sam's Clean Filing Desktop synced through Google Drive where locked files stay client-side encrypted (`CFENC1` AES-256-GCM).

---

## 3. Feature Priorities & Exclusions
- **Features to Emphasize:**
  - Tactile 3D Filing Cabinet home screen (`IN`, `📌 ESSENTIALS`, `FILES` + `⏳ Temporary` & `🔒 Locked` subdrawers)
  - Fast intake in the moment: `Scan Document` (`PDF`/`JPG`), incoming Android Share Sheet straight from chat, and empty-start `Quick Note`
  - Instant search & clean drawer retrieval (`File Cabinet`, `Temporary Files`, `Pinned Essentials`)
  - Real 4-digit PIN protection & client-side `CFENC1` encryption offline, on Google Drive, and across quick actions (Open, Download, Share, Edit, Lock/Unlock, Delete)
  - Cross-device sync with Desktop/Web & iOS via Personal Google Drive (plus `"Local Only"` offline reliability)
- **Features to Minimize (mention briefly only):**
  - Partner/family Google Drive cabinet sharing (`Share Cabinet with Partner / Wife`)
  - Bilingual English (LTR) & Hebrew (RTL) language toggle
  - Trash & Restore
- **Features to Exclude (keep out of video & captures):**
  - Google Cloud OAuth setup, `CLEAN_VAULT_SETUP_GUIDE.md`, developer Gradle/Xcode build instructions, APK sideloading details
  - Any real user emails, tokens, notifications, or live OAuth account sign-in screens

---

## 4. Narrative Approach & Tone
- **Selected Narrative Approach(es):** `scenario-driven`, `problem-solution`
- **Emotional Tone:** Aspirational calm and quiet confidence—making the viewer feel how good it is to lean back relaxed (`Sam`) right beside someone overwhelmed and scrambling (`Alex`).
- **Story Spine:**
  - **Opening Hook:** Frame the emotional and practical contrast immediately (*"Next to someone frustrated and lost, Sam finishes in seconds and relaxes. Which one do you want to be?"*).
  - **Middle Progression:** Five grounded everyday moments in full-screen `9:16`—Receipt scan → Warranty search relief → Shared wedding invite relaxed in `Temporary` → Security code locked in a `Quick Note` → Offline passport unlock on a plane while leaning back relaxed + PIN-gated quick actions → Encrypted bank PDF on Desktop & offline/Drive sync options.
  - **Desired Conclusion / CTA:** Aspirational calm payoff—be the person who is calm and ready right beside the scramble; file once in Clean Filing, and relax.

---

## 5. Visual & Cinematic Style (Independent Decision)
- **Visual & Cinematic Style:** Crisp **Deep-Indigo Frame (`#1E1B4B`) + Luminous Clean Filing Claymorphic UI** (`#F4F2FA` / `#7C3AED` / `#FFB703` / `#2563EB`) for mobile captures, shifting to Clean Filing's matching **Dark Studio Palette (`#070913`)** for the Desktop Web scene (`S10`). Minimalist `Plus Jakarta Sans` typography, 1–2 short mobile-readable lines per slide, restrained transitions, and subtle instrumental bed (`10–15%` / `-22 dB`).
- **Narration Voice Profile:** Professional male English narration (clear, conversational, steady pace ~115–125 WPM).
- **Reference Videos / Style Notes:** Derived directly from Clean Filing's claymorphic mobile palette and Desktop PWA palette in `01_App_Analysis.md`; avoids horizontal split screens so phone UI stays crisp and readable in `9:16`.

---

## 6. Downstream Alignment Guardrails
- `02_Storyboard.md` follows the narrative approach, one-scene two-person contrast, hook, conclusion, and feature exclusions above.
- `03_Screenshots/` and `04_Screen_Recordings/` depict demo scenarios (`Coffee Maker Warranty`, `Maya & Sam Wedding Invite`, `Home Gate & Alarm Codes`, `Passport Scan - Alex Rivera`, `Bank Statement 2026`) in an isolated test environment with zero personal data.
- `05_Presentation.pptx` & `06_Narration.md` embody the visual style and emotional tone.
- `07_Google_Vids_Instructions.md` aligns music mood, pacing, and Gemini steering cues with this brief.
