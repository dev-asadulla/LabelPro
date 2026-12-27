# Public QR Landing Pages (`web-public/`)

This standalone static frontend renders **Dynamic Business Profile** (`/business/{publicId}`) and **Dynamic Product** (`/product/{publicId}`) QR landing pages directly from the `publicBusinesses` and `publicProducts` Firestore collections — **100% compatible with the Firebase Spark (Free) plan with zero Cloud Functions**.

## Security Model
- Reads only strictly allowlisted public documents via Firestore REST (`allow list: if false`).
- Uses safe DOM creation (`document.createElement` / `textContent`) with zero `innerHTML`.
- Validates every URL scheme (`https:`, `http:`, `tel:`, `mailto:`), HEX color, and base64 image data URI.
- Disabled or deleted profiles/products cleanly display an "Unavailable" page.

## Deployment Options (Free Static Hosting)

### Option 1 — Firebase Hosting (Spark Free)
1. Merge the `"hosting"` block from `firebase.hosting.example.json` into root `firebase.json`.
2. Deploy rules and hosting manually when ready:
   ```bash
   firebase deploy --only firestore:rules
   firebase deploy --only hosting
   ```
3. Copy your live HTTPS URL (e.g. `https://labelpro-business.web.app`) into the app under **Settings → Public Profile & QR Pages → Hosted HTTPS Domain**.

### Option 2 — Cloudflare Pages / Netlify / Vercel
Deploy the `web-public/` directory as a static site and add SPA rewrites for `/business/*` and `/product/*` to `/index.html`:
- **Netlify (`_redirects`):** `/business/* /index.html 200` and `/product/* /index.html 200`
- **Vercel (`vercel.json`):** rewrite `/business/:id` and `/product/:id` to `/index.html`
- **Query fallback (no rewrite needed):** `?type=business&id=...` and `?type=product&id=...`
