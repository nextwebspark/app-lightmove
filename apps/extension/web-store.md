# Publishing UNCAVA Capture to the Chrome Web Store

The runbook for the first submission and every update after it, with the listing and privacy answers
written out to paste. Keep it in step with `manifest.config.ts`: the store rejects a listing whose
disclosures do not match what the package actually asks for.

## 1. Build the package

```bash
cd apps/extension
LM_WORKSPACE_ORIGIN=https://beta.uncava.com npm run build:release
# → release/lightmove-capture-<version>.zip
```

The origin is baked into `host_permissions` and `externally_connectable`. Pointing a later release at a
different domain is a permission change: it goes through review again, and Chrome disables every
installed copy until its user accepts the new permission. Settle the domain before the first submission.

Every update after the first needs `version` in `package.json` raised — the store refuses a package
whose version is not higher than the live one.

## 2. One-time account setup

At [the developer dashboard](https://chrome.google.com/webstore/devconsole):

1. Register with the company Google account ($5, once). A Google Group as a group publisher lets more
   than one person manage the item.
2. Turn on 2-Step Verification for that account — publishing is refused without it.
3. Account → verify the contact email, and declare **trader** status (an EU requirement for a business
   publisher). The trader address, email and phone are shown publicly on the listing.

## 3. Create the item and wire its id

1. **Add new item** → upload the zip. The item is created as a draft and its id is shown at once.
2. Set the `EXTENSION_ID` variable to that id: the repository variable, **and** the `eu` environment's
   variable if it has its own (an environment variable shadows the repository one).
3. Do **not** redeploy yet. Installed beta copies (`uncava-capture-beta.zip`) carry the development id;
   the deploy allow-lists one id, so redeploying now would cut them off for the whole review.

## 4. Store listing tab

| Field | Value |
|---|---|
| Name | From the manifest: `UNCAVA` |
| Summary | From the manifest description |
| Category | Productivity → Workflow & Planning |
| Language | English |
| Store icon | `public/icons/uncava-app-icon-light-128.png` |
| Screenshots | 1–5, 1280×800 PNG: the panel on a company page, on a person page, the filed record. Use your own profile or company page — not a third party's personal data |
| Small promo tile | 440×280 PNG |
| Homepage / support URL | `https://uncava.com` |

Description:

```text
UNCAVA Capture saves the LinkedIn profile or company page you are viewing into a position in your Uncava workspace, without leaving the page.

• Pick a position once; the side panel follows you from profile to profile.
• See at a glance whether the person or company is already on the position, who filed them and when.
• Save a person with a pipeline status, tags and a note, or a company into the position's universe.
• Undo a capture straight from the panel.

What it reads: only the name and the address of the LinkedIn person or company page you save. It makes no requests to LinkedIn, runs on no other site, and sends what you save only to your own Uncava workspace.

Requires an Uncava account. Sign in to Uncava in the same browser, then connect the extension once from its panel.

UNCAVA is not affiliated with or endorsed by LinkedIn.
```

## 5. Privacy tab

**Single purpose**

```text
Save the LinkedIn person or company page the user is viewing into a position (an executive-search mandate) in the user's own Uncava workspace.
```

**Permission justifications**

| Permission | Justification |
|---|---|
| `storage` | Keeps the extension's sign-in session, the last position used, and the panel's settings on the device. |
| `scripting` | Injects the bundled page reader into the active LinkedIn tab, only when the side panel is open on it, to read the page's name. |
| `sidePanel` | The capture form is a side panel, so it stays open while the user moves between LinkedIn profiles. |
| `tabs` | Reads the active tab's address to tell a LinkedIn person or company page from any other page, and to enable the panel on LinkedIn tabs only. Page content is never read from this permission. |
| `offscreen` | A hidden page that watches the browser's light/dark setting, which a service worker cannot read, so the toolbar icon stays visible on either theme. It reads no site. |
| Host `*://*.linkedin.com/*` | The one site the extension reads, so the panel keeps working profile to profile without a prompt on every tab. |
| Host `https://beta.uncava.com/*` | The user's Uncava workspace: the only server the extension talks to. |

**Remote code:** No, I am not using remote code. Everything is in the package; the CSP is the MV3 default.

**Data usage** — tick these:

| Category | Why |
|---|---|
| Personally identifiable information | The name of the person whose LinkedIn page is saved; the signed-in user's name and email shown in Settings. |
| Authentication information | The extension's own session tokens, kept on the device and sent only to the workspace. |
| Web history | The address of the LinkedIn page being saved is sent with it, as the record's source. |
| Website content | The name read from the LinkedIn page. |

Leave the rest unticked: no health, financial, location, personal communications or user activity
(no keystroke, click or browsing monitoring).

Tick all three certifications (not sold to third parties; not used or transferred for purposes unrelated
to the single purpose; not used to determine creditworthiness or for lending).

**Privacy policy URL:** `https://uncava.com/privacy` — its `#extension` section is what the manifest's
`homepage_url` and the panel's "How we handle it" link open. It must describe the reading, storing and
sending above.

## 6. Test instructions tab

Reviewers sign in. Without a working account the item is rejected as non-functional.

1. Create a reviewer account in a demo workspace — membership is invitation-only, so an admin invites a
   mailbox you control. Give it a seat on one live position, and no two-factor.
2. Paste:

```text
1. Sign in at https://beta.uncava.com with the credentials below.
2. Open any LinkedIn company page, e.g. https://www.linkedin.com/company/google/, signed in to LinkedIn.
3. Click the UNCAVA toolbar icon (or Alt+Shift+L) to open the side panel, then "Open Uncava". The tab that opens connects the extension and closes itself.
4. Pick the position "Chrome review" at the top of the panel, then "Add to position". The company now appears on that position's Companies page at https://beta.uncava.com.
5. On any LinkedIn profile page (/in/...), the same panel adds the person.

Email: <reviewer email>
Password: <reviewer password>
```

## 7. Distribution tab

- **Visibility: Unlisted.** Installable by anyone with the link, not searchable. Customer firms are
  separate Google domains, so Private (one Workspace domain) does not fit; Public can follow later.
- Regions: all.

## 8. Submit, then switch the id

1. **Submit for review** with **publish automatically after approval turned off** (deferred publishing),
   so the store version does not go live before the app knows its id.
2. On approval: redeploy the current release tag (Actions → Deploy → Run workflow, the live tag and
   target). That puts the store id into the API's CORS list and the `/extension/connect` page.
3. Click **Publish** in the dashboard.
4. Smoke test: install from the store link, open the panel on a LinkedIn page, Connect — the tab must
   close and the panel show the position picker. "Extension not detected" means the deploy still carries
   the old id.
5. Beta testers remove the unpacked beta copy and install from the store link: the deploy now trusts the
   store id only, so the beta copy can no longer pair.

## Updates

Raise `version` in `package.json`, rebuild (§1), **Package → Upload new package**, submit. The id never
changes again, so no redeploy is needed — unless the update adds a permission or host, which reviews
again and asks every user to accept it.
