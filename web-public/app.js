"use strict";

/**
 * LabelPro Business — Static Public QR Landing Page Renderer (Spark-free).
 *
 * Security guarantees:
 * - Reads ONLY publicBusinesses/{publicId} and publicProducts/{publicId} via Firestore REST.
 * - Uses strict DOM element construction (document.createElement / textContent) — zero innerHTML.
 * - Validates every external URL scheme (http/https, tel:, mailto:) before attaching href.
 * - Validates logo/product image data URLs strictly (image/png|jpeg|webp base64 only).
 * - Validates HEX theme colors before setting CSS variables.
 */

const FIREBASE_PROJECT_ID = "labelpro-business";
const FIRESTORE_DB_ID = "(default)";
const FIRESTORE_REST_BASE =
  `https://firestore.googleapis.com/v1/projects/${FIREBASE_PROJECT_ID}/databases/${encodeURIComponent(FIRESTORE_DB_ID)}/documents`;

const HEX_RE = /^#[0-9A-Fa-f]{6}$/;
const SAFE_DATA_IMG_RE = /^data:image\/(png|jpeg|jpg|webp);base64,[A-Za-z0-9+/=]+$/;
const SAFE_ID_RE = /^[A-Za-z0-9_-]{8,64}$/;

function safeHex(val, fallback) {
  return typeof val === "string" && HEX_RE.test(val.trim()) ? val.trim() : fallback;
}

function safeHttpUrl(raw) {
  if (typeof raw !== "string") return "";
  const trimmed = raw.trim();
  if (!trimmed) return "";
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol === "https:" || parsed.protocol === "http:") {
      return parsed.href;
    }
  } catch (_) {
    return "";
  }
  return "";
}

function safeTelUrl(raw) {
  if (typeof raw !== "string") return "";
  const cleaned = raw.replace(/[^0-9+]/g, "");
  return cleaned ? `tel:${cleaned}` : "";
}

function safeMailtoUrl(raw) {
  if (typeof raw !== "string") return "";
  const trimmed = raw.trim();
  if (!trimmed || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmed)) return "";
  return `mailto:${trimmed}`;
}

function safeWhatsAppUrl(phone, message) {
  if (typeof phone !== "string") return "";
  const digits = phone.replace(/\D/g, "");
  if (!digits) return "";
  const base = `https://wa.me/${digits}`;
  return message && message.trim()
    ? `${base}?text=${encodeURIComponent(message.trim())}`
    : base;
}

function safeImageSrc(raw) {
  if (typeof raw !== "string") return "";
  const trimmed = raw.trim();
  if (SAFE_DATA_IMG_RE.test(trimmed)) return trimmed;
  return safeHttpUrl(trimmed);
}

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined && text !== null) node.textContent = String(text);
  return node;
}

function parseFirestoreValue(v) {
  if (!v || typeof v !== "object") return undefined;
  if ("stringValue" in v) return v.stringValue;
  if ("booleanValue" in v) return Boolean(v.booleanValue);
  if ("integerValue" in v) return Number(v.integerValue);
  if ("doubleValue" in v) return Number(v.doubleValue);
  if ("nullValue" in v) return null;
  if ("arrayValue" in v) {
    const vals = v.arrayValue.values || [];
    return vals.map(parseFirestoreValue);
  }
  if ("mapValue" in v) {
    const out = {};
    const fields = v.mapValue.fields || {};
    Object.keys(fields).forEach((k) => {
      out[k] = parseFirestoreValue(fields[k]);
    });
    return out;
  }
  return undefined;
}

function parseFirestoreDoc(json) {
  if (!json || !json.fields) return null;
  const data = {};
  Object.keys(json.fields).forEach((k) => {
    data[k] = parseFirestoreValue(json.fields[k]);
  });
  return data;
}

function formatMoney(amount, currency) {
  const n = Number(amount || 0);
  const symbolMap = { BDT: "৳", USD: "$", EUR: "€", GBP: "£", INR: "₹" };
  const sym = symbolMap[currency] || `${currency || "BDT"} `;
  return `${sym}${n.toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
}

function resolveRoute() {
  const path = window.location.pathname.replace(/\/+$/, "");
  const bizMatch = path.match(/^\/business\/([A-Za-z0-9_-]{8,64})$/);
  if (bizMatch) return { type: "business", id: bizMatch[1] };
  const prodMatch = path.match(/^\/product\/([A-Za-z0-9_-]{8,64})$/);
  if (prodMatch) return { type: "product", id: prodMatch[1] };

  const params = new URLSearchParams(window.location.search);
  const qType = params.get("type");
  const qId = params.get("id") || "";
  if ((qType === "business" || qType === "product") && SAFE_ID_RE.test(qId)) {
    return { type: qType, id: qId };
  }
  return null;
}

function applyTheme(primary, secondary, accent) {
  const root = document.documentElement;
  root.style.setProperty("--brand-primary", safeHex(primary, "#0ea5e9"));
  root.style.setProperty("--brand-secondary", safeHex(secondary, "#0f172a"));
  root.style.setProperty("--brand-accent", safeHex(accent, "#10b981"));
}

function makeActionButton(label, subText, href, variantClass) {
  if (!href) return null;
  const a = document.createElement("a");
  a.className = `btn-link${variantClass ? " " + variantClass : ""}`;
  a.href = href;
  if (href.startsWith("http://") || href.startsWith("https://")) {
    a.target = "_blank";
    a.rel = "noopener noreferrer";
  }
  a.appendChild(el("span", "", label));
  if (subText) a.appendChild(el("span", "btn-sub", subText));
  return a;
}

function renderMessageState(title, message) {
  const app = document.getElementById("app");
  app.textContent = "";
  const card = el("div", "card state-card");
  card.appendChild(el("h2", "", title));
  card.appendChild(el("p", "", message));
  app.appendChild(card);
}

function renderBusinessPage(biz) {
  if (!biz || biz.enabled !== true) {
    renderMessageState(
      "Business Profile Unavailable",
      "This business page has been disabled or is no longer available."
    );
    return;
  }

  applyTheme(biz.primaryHex, biz.secondaryHex, biz.accentHex);
  document.title = biz.name || "Business Profile";

  const app = document.getElementById("app");
  app.textContent = "";

  const card = el("article", "card");
  const hero = el("header", "hero");

  if (biz.showLogo !== false) {
    const logoWrap = el("div", "logo-wrap");
    const imgSrc = safeImageSrc(biz.logoDataUrl);
    if (imgSrc) {
      const img = document.createElement("img");
      img.src = imgSrc;
      img.alt = `${biz.name || "Business"} logo`;
      logoWrap.appendChild(img);
    } else {
      const initial = (biz.name || "B").trim().charAt(0).toUpperCase() || "B";
      logoWrap.appendChild(el("span", "logo-fallback", initial));
    }
    hero.appendChild(logoWrap);
  }

  hero.appendChild(el("h1", "", biz.name || "Business Profile"));
  if (biz.showTagline !== false && biz.tagline) {
    hero.appendChild(el("p", "tagline", biz.tagline));
  }
  const loc = [biz.city, biz.country].filter(Boolean).join(", ");
  if (biz.showAddress !== false && loc) {
    hero.appendChild(el("span", "location-pill", loc));
  }
  card.appendChild(hero);

  const body = el("div", "body-section");
  if (biz.showDescription !== false && biz.description) {
    body.appendChild(el("p", "description", biz.description));
  }

  const actions = el("div", "actions");
  const addBtn = (btn) => { if (btn) actions.appendChild(btn); };

  if (biz.showWhatsapp !== false) {
    addBtn(makeActionButton("WhatsApp", biz.whatsapp, safeWhatsAppUrl(biz.whatsapp, biz.whatsappDefaultMessage || ""), "whatsapp"));
  }
  if (biz.showPhone !== false) {
    addBtn(makeActionButton("Call Business", biz.phone, safeTelUrl(biz.phone), "primary"));
  }
  if (biz.showMessenger !== false) {
    addBtn(makeActionButton("Messenger", "Message us", safeHttpUrl(biz.messengerUrl), "messenger"));
  }
  if (biz.showEmail !== false) {
    addBtn(makeActionButton("Email", biz.email, safeMailtoUrl(biz.email), ""));
  }
  if (biz.showWebsite !== false) {
    addBtn(makeActionButton("Website", biz.website, safeHttpUrl(biz.website), ""));
  }
  if (biz.showFacebook !== false) {
    addBtn(makeActionButton("Facebook", "Visit page", safeHttpUrl(biz.facebookUrl), "facebook"));
  }
  if (biz.showInstagram !== false) {
    addBtn(makeActionButton("Instagram", "Follow us", safeHttpUrl(biz.instagramUrl), ""));
  }
  if (biz.showYoutube !== false) {
    addBtn(makeActionButton("YouTube", "Watch channel", safeHttpUrl(biz.youtubeUrl), ""));
  }
  if (biz.showTiktok !== false) {
    addBtn(makeActionButton("TikTok", "View profile", safeHttpUrl(biz.tiktokUrl), ""));
  }
  if (biz.showMaps !== false) {
    addBtn(makeActionButton("Google Maps", "Open location", safeHttpUrl(biz.mapsUrl), ""));
  }

  if (actions.childNodes.length > 0) body.appendChild(actions);

  if (biz.showAddress !== false && biz.address) {
    body.appendChild(el("div", "address-box", `Address: ${biz.address}`));
  }

  card.appendChild(body);
  app.appendChild(card);
}

function renderProductPage(prod) {
  if (!prod || prod.enabled !== true) {
    renderMessageState(
      "Product Unavailable",
      "This product page has been unpublished, disabled, or removed."
    );
    return;
  }

  applyTheme(prod.businessPrimaryHex, "#0f172a", prod.businessAccentHex);
  document.title = prod.name ? `${prod.name} — ${prod.businessName || ""}` : "Product Details";

  const app = document.getElementById("app");
  app.textContent = "";
  const card = el("article", "card");

  // Business header bar
  const bizChip = el("div", "biz-chip");
  const bizLogoSrc = safeImageSrc(prod.businessLogoDataUrl);
  if (bizLogoSrc) {
    const img = document.createElement("img");
    img.src = bizLogoSrc;
    img.alt = `${prod.businessName || "Business"} logo`;
    bizChip.appendChild(img);
  } else {
    bizChip.appendChild(el("div", "biz-chip-fallback", (prod.businessName || "B").charAt(0).toUpperCase()));
  }
  bizChip.appendChild(el("div", "biz-chip-name", prod.businessName || "Business"));
  card.appendChild(bizChip);

  // Product image
  const prodImgSrc = safeImageSrc(prod.imageDataUrl);
  if (prodImgSrc) {
    const imgBox = el("div", "product-image-box");
    const img = document.createElement("img");
    img.src = prodImgSrc;
    img.alt = prod.name || "Product image";
    imgBox.appendChild(img);
    card.appendChild(imgBox);
  }

  const body = el("div", "body-section");
  body.appendChild(el("h1", "", prod.name || "Product"));

  // Price & availability
  if (prod.showPrice === true || prod.showAvailability === true) {
    const priceRow = el("div", "price-row");
    if (prod.showPrice === true) {
      const disc = Number(prod.discountPercent || 0);
      const effectivePrice = Number(prod.sellingPrice || 0) * (1 - Math.min(100, Math.max(0, disc)) / 100);
      priceRow.appendChild(el("span", "price", formatMoney(effectivePrice, prod.currency || "BDT")));
    }
    if (prod.showAvailability === true) {
      const inStock = prod.inStock === true;
      priceRow.appendChild(el("span", `badge ${inStock ? "in-stock" : "out-stock"}`, inStock ? "In Stock" : "Out of Stock"));
    }
    body.appendChild(priceRow);
  }

  if (prod.description) {
    body.appendChild(el("p", "description", prod.description));
  }

  // Metadata grid (public fields only)
  const metaRows = [];
  if (prod.sku) metaRows.push(["SKU", prod.sku]);
  if (prod.barcode) metaRows.push(["Barcode", prod.barcode]);
  if (prod.category) metaRows.push(["Category", prod.category]);
  if (prod.brand) metaRows.push(["Brand", prod.brand]);
  if (Array.isArray(prod.variants) && prod.variants.length > 0) metaRows.push(["Variants", prod.variants.join(", ")]);
  if (prod.unit) metaRows.push(["Unit", prod.unit]);
  if (prod.showBatch === true && prod.batchNumber) metaRows.push(["Batch", prod.batchNumber]);
  if (prod.showMfgDate === true && prod.mfgDate) metaRows.push(["MFG Date", prod.mfgDate]);
  if (prod.showExpiryDate === true && prod.expiryDate) metaRows.push(["Expiry Date", prod.expiryDate]);

  if (metaRows.length > 0) {
    const grid = el("div", "meta-grid");
    metaRows.forEach(([k, v]) => {
      const row = el("div", "meta-row");
      row.appendChild(el("span", "meta-label", k));
      row.appendChild(el("span", "meta-value", v));
      grid.appendChild(row);
    });
    body.appendChild(grid);
  }

  // Action buttons
  const actions = el("div", "actions");
  const addBtn = (btn) => { if (btn) actions.appendChild(btn); };
  if (prod.whatsappOrderEnabled === true && prod.businessWhatsapp) {
    const msg = `Hello, I am interested in ordering ${prod.name || "this product"} from ${prod.businessName || "your store"}.\n${window.location.href}`;
    addBtn(makeActionButton("Order on WhatsApp", "Prefilled message", safeWhatsAppUrl(prod.businessWhatsapp, msg), "whatsapp"));
  }
  addBtn(makeActionButton("Call Business", prod.businessPhone, safeTelUrl(prod.businessPhone), "primary"));
  addBtn(makeActionButton("Visit Website", prod.businessWebsite, safeHttpUrl(prod.businessWebsite), ""));
  addBtn(makeActionButton("Visit Facebook", "View page", safeHttpUrl(prod.businessFacebookUrl), "facebook"));
  if (prod.businessPublicId && SAFE_ID_RE.test(prod.businessPublicId)) {
    addBtn(makeActionButton("Open Business Profile", "All contacts & links", `/business/${prod.businessPublicId}`, ""));
  }
  if (actions.childNodes.length > 0) body.appendChild(actions);

  card.appendChild(body);
  app.appendChild(card);
}

async function init() {
  const route = resolveRoute();
  if (!route) {
    renderMessageState(
      "Page Not Found",
      "Scan a valid business or product QR code to view its public details."
    );
    return;
  }

  const collection = route.type === "business" ? "publicBusinesses" : "publicProducts";
  const endpoint = `${FIRESTORE_REST_BASE}/${collection}/${encodeURIComponent(route.id)}`;

  try {
    const res = await fetch(endpoint, { headers: { Accept: "application/json" } });
    if (res.status === 403 || res.status === 404) {
      renderMessageState(
        route.type === "business" ? "Business Profile Unavailable" : "Product Unavailable",
        "This page has been disabled, unpublished, or removed by the business owner."
      );
      return;
    }
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const json = await res.json();
    const data = parseFirestoreDoc(json);
    if (route.type === "business") renderBusinessPage(data);
    else renderProductPage(data);
  } catch (_) {
    renderMessageState(
      "Unable to Load Page",
      "Please check your internet connection and try scanning the QR code again."
    );
  }
}

init();
