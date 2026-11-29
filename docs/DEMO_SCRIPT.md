# Demo script

A demo of about 5 minutes showing the whole loop: post → semantic match → claim → accept →
both items returned. It works on **one phone** (switching accounts) or on **two phones** (the
data goes through Firestore).

## Before the demo

- [ ] A **debug** build is installed (`./gradlew installDebug`), so Profile → Debug tools exists.
- [ ] `app/google-services.json` was present at build time, and `firebase/firestore.rules` is
      published in the console.
- [ ] The phone has internet: sync and map tiles need it.
- [ ] Two accounts exist. The project's test accounts are **Riya** (`riya.test@matchit.dev`) and
      **Aman** (`aman.test@matchit.dev`); or create your own on the Register screen beforehand
      (registration needs the network).
- [ ] **Clean slate** (recommended): the Phase 7 demo items are still in Firebase. Log in as
      each account and use Profile → Debug tools → **Remove my demo items**, so the live pair
      below is the only obvious match. (Or keep them; see "Variant: a busy feed".)
- [ ] On an emulator: set a location under Extended controls → Location, so "Use my location"
      and the Map's blue dot work.
- [ ] Rehearse once: the live pair should show Riya's item as Aman's **top** match.

## The main demo (one phone)

### 1. Riya posts a FOUND item

1. Log in as **Riya**.
2. Home → **Post item** (the + button).
3. Choose **I found something**, then fill in:
   - Title: `Black earphone case`
   - Description: `Small black case with a sticker on the lid, found on a bench`
   - Category: Electronics · Colour: `black` · Date: today
   - Zone: any block (e.g. Block 34), or **Use my location** / **Pick on map** for an exact pin
   - Verification question: `What sticker is on it?`
4. **Post item**. The app opens the new item.

*Point out:* the Post button stays disabled until the form is valid, and the question field
only appears for Found items. The item shows up at once even offline, because it's saved to
Room first and uploaded in the background (Logcat `tag:MatchIt/SyncManager`).

### 2. Aman posts the LOST item, worded differently

1. Profile → **Log out** → log in as **Aman**.
2. Post item → **I lost something**:
   - Title: `Lost my JBL earbuds cover`
   - Description: `Dark earbuds pouch, lost after class`
   - Category: Electronics · Colour: `black` · Date: today · Zone: the same block as Riya's
3. **Post item**. On the item screen, **Possible matches** lists Riya's "Black earphone case"
   at the top (in rehearsal on the real model, true pairs scored about 0.89–0.96).
4. Tap **Why this match** to show the breakdown: text similarity, same category, same zone,
   0 days apart.

*Point out:* the two posts share no important word ("earphone case" vs "earbuds cover"). The
match comes from the on-device sentence embedding, with no server and no API key. Try the
search box on Home too: type `headphone pouch` on the Found tab and the list reorders by
meaning (check this phrase during the rehearsal).

### 3. Aman claims it

1. Tap Riya's item in the matches → **This is mine**.
2. The sheet shows Riya's question. Answer `A yellow smiley sticker`, add an optional message, and
   keep the preselected link to the lost post.
3. **Send claim**.

*Point out:* the claim is a new document owned by Aman. He can't change Riya's item; her phone
marks it "Claim pending" when it sees the claim.

### 4. Riya accepts

1. Log out → log in as **Riya**.
2. The **Claims** tab has a badge. Open **On my items** and read Aman's answer.
3. **Accept** → confirm.

*Point out:* accepting runs one Room transaction (claim ACCEPTED, item RETURNED, other pending
claims rejected) and then syncs.

### 5. Both items are RETURNED

1. Riya's found item now shows **Returned**.
2. Log out → log in as **Aman**. His claim shows **Accepted**, and his lost post shows
   **Returned**. His own phone set it when it saw the accepted claim, because only he may write
   his item.

## Two-phone version

Same steps, but Riya and Aman stay logged in on their own phones.

- Step 3 → step 4: while Riya's app is open, Aman's claim arrives through the live listener: a
  snackbar "Aman claimed one of your items" with **View**, plus the badge. There's no push
  notification (that needs Cloud Functions, which the free plan doesn't include), so the app must
  be open to see it.
- Step 4 → step 5: Aman's lost post flips to Returned within a few seconds of Riya accepting.

## Variant: a busy feed (demo data)

Shows the ranking among many items, with distractors.

1. As **Riya**: Profile → Debug tools → **Seed 10 demo FOUND items**.
2. As **Aman**: Debug tools → **Seed 10 demo LOST items**.
3. Open any of Aman's lost posts. The five planted pairs (earbuds cover ↔ earphone case,
   reading glasses ↔ specs, ID card ↔ identity card, purse ↔ wallet, water bottle ↔ flask) each
   show their partner first. Distractors such as a hoodie or calculator rank lower.
4. The **Map** tab shows them as coloured dots (Lost and Found in different colours). Tap one
   for a preview.
5. Clean up afterwards with **Remove my demo items** on each account.

## Extra things to show if asked

| Feature | How |
|---|---|
| Offline-first | Airplane mode → post an item (it appears at once) → airplane mode off → it uploads (Profile shows the sync status) |
| Draft survives process death | Start a post, press Home, run `adb shell am kill com.matchitcampus.app`, reopen: the draft is still there |
| Near me | Home → **Near me** chip: the feed sorts by distance and cards show metres |
| Responsive layout | Rotate to landscape (navigation rail); on a tablet or `adb shell wm size 2560x1600` + `wm density 320` the Home screen shows list and detail side by side |
| Dark theme | Switch the phone's theme; on Android 12+ colours follow the wallpaper |
| Crash analysis | Debug tools → **Throw test exception**, then read the trace in Logcat (see `docs/DEBUGGING.md`) |
| Zone capture | Debug tools → Zone capture → **Set here** on a zone (uses the current precise location) → **Copy JSON** |

## If something goes wrong

| Symptom | Likely cause |
|---|---|
| "Can't reach the server" on login | No internet, or (emulator) Wi-Fi switched off in the emulator |
| Items never upload; Logcat shows `PERMISSION_DENIED` | Rules not published in the Firebase console |
| No matches at all | Both posts are by the same account (they never match), or one is no longer Open, or the dates are more than 30 days apart |
| Map is grey | No internet for the OpenFreeMap tiles |
| "Use my location" fails on the emulator | No location set in Extended controls → Location |
