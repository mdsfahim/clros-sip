# CLros Phone Landing Page (`clrosphone.msf.pro.bd`)

Static GitHub Pages website for **CLros Phone** ready to upload to a separate GitHub repository.

## 1. Configure Your GitHub Releases Link

Open `app.js` and update lines 7–8 with your GitHub username and the repository where you publish CLros Phone APK releases:

```js
const CLROS_CONFIG = {
  githubOwner: "YOUR_GITHUB_USERNAME",
  githubRepo: "clros-phone",
  fallbackVersion: "1.1.5.6",
  ...
};
```

Once set, the landing page automatically fetches your latest GitHub Release tag, APK file size, and direct `.apk` download link (falling back cleanly to `/releases/latest` if unavailable).

## 2. Upload to Your GitHub Pages Repository

1. Create a new public GitHub repository (for example, `clrosphone-site`).
2. Upload all files from this `landing-page/` folder (`index.html`, `privacy.html`, `styles.css`, `app.js`, `favicon.svg`, `CNAME`) to the root of the `main` branch.
3. In the repository, go to **Settings → Pages**:
   - **Source**: Deploy from a branch
   - **Branch**: `main` / `/ (root)` → click **Save**

## 3. Connect `clrosphone.msf.pro.bd` DNS

In your `msf.pro.bd` DNS panel (Cloudflare, Namecheap, cPanel, etc.), add one **CNAME** record:

| Type  | Host / Name  | Target / Value                     | Proxy (if Cloudflare) |
|-------|--------------|------------------------------------|-----------------------|
| CNAME | `clrosphone` | `<your-github-username>.github.io` | DNS only (grey cloud) initially for GitHub SSL verification |

Wait 5–15 minutes for DNS propagation, then return to **Settings → Pages** in GitHub and check **Enforce HTTPS**.

Your site will be live at:
- **Homepage:** `https://clrosphone.msf.pro.bd`
- **Privacy Policy:** `https://clrosphone.msf.pro.bd/privacy.html`
