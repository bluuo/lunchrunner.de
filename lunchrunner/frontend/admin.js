// Admin-Bereich: Keycloak-Login (Authorization Code + PKCE, ohne Bibliothek), Produkte, Einstellungen, Rückmeldungen.
(() => {
  const { money, esc, api, toast } = LR;
  const KC = {
    issuer: "https://auth.barborka.de/realms/lunchrunner",
    client: "lunchrunner-admin",
  };
  const REDIRECT = `${location.origin}/admin`;
  const TOKEN_KEY = "lr_admin_token";
  const PKCE_KEY = "lr_admin_pkce";
  const DAYS = [["MONDAY", "Mo"], ["TUESDAY", "Di"], ["WEDNESDAY", "Mi"], ["THURSDAY", "Do"], ["FRIDAY", "Fr"], ["SATURDAY", "Sa"], ["SUNDAY", "So"]];

  let token = null;
  let products = [];
  let editing = null; // Produkt im Editor (null = neu)

  // ---------- PKCE ----------
  function b64url(bytes) {
    let s = "";
    bytes.forEach((b) => (s += String.fromCharCode(b)));
    return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
  }
  function randomString(n) {
    const a = new Uint8Array(n);
    crypto.getRandomValues(a);
    return b64url(a);
  }
  async function challengeFor(verifier) {
    const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(verifier));
    return b64url(new Uint8Array(digest));
  }

  async function login() {
    const verifier = randomString(48);
    const state = randomString(16);
    sessionStorage.setItem(PKCE_KEY, JSON.stringify({ verifier, state }));
    const params = new URLSearchParams({
      client_id: KC.client,
      redirect_uri: REDIRECT,
      response_type: "code",
      scope: "openid",
      code_challenge: await challengeFor(verifier),
      code_challenge_method: "S256",
      state,
    });
    location.href = `${KC.issuer}/protocol/openid-connect/auth?${params}`;
  }

  async function handleCallback() {
    const params = new URLSearchParams(location.search);
    const code = params.get("code");
    const state = params.get("state");
    const saved = JSON.parse(sessionStorage.getItem(PKCE_KEY) || "null");
    history.replaceState(null, "", "/admin");
    sessionStorage.removeItem(PKCE_KEY);
    if (!code || !saved || saved.state !== state) {
      throw new Error("Anmeldung ungültig oder abgelaufen. Bitte erneut anmelden.");
    }
    const res = await fetch(`${KC.issuer}/protocol/openid-connect/token`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "authorization_code",
        client_id: KC.client,
        redirect_uri: REDIRECT,
        code,
        code_verifier: saved.verifier,
      }),
    });
    if (!res.ok) throw new Error("Token konnte nicht abgerufen werden.");
    const data = await res.json();
    storeToken(data.access_token);
  }

  function storeToken(accessToken) {
    token = accessToken;
    sessionStorage.setItem(TOKEN_KEY, accessToken);
  }

  function loadToken() {
    const t = sessionStorage.getItem(TOKEN_KEY);
    if (!t) return null;
    try {
      const payload = JSON.parse(atob(t.split(".")[1].replace(/-/g, "+").replace(/_/g, "/")));
      if (payload.exp * 1000 < Date.now() + 30000) return null;
      return t;
    } catch {
      return null;
    }
  }

  function logout() {
    sessionStorage.removeItem(TOKEN_KEY);
    token = null;
    location.replace("/");
  }

  // ---------- API mit Token ----------
  async function adminApi(path, opts = {}) {
    try {
      return await api(path, { ...opts, token });
    } catch (err) {
      if (err.status === 401 || err.status === 403) {
        if (err.status === 401) logout();
        throw new Error(err.status === 403 ? "Keine Berechtigung (Rolle lunchrunner-admin fehlt)." : "Sitzung abgelaufen.");
      }
      throw err;
    }
  }

  // ---------- Ansichten ----------
  function showLogin(msg = "") {
    document.getElementById("loginView").classList.remove("hidden");
    document.getElementById("appView").classList.add("hidden");
    document.getElementById("adminNav").classList.add("hidden");
    document.getElementById("loginMsg").textContent = msg;
  }

  function showApp() {
    document.getElementById("loginView").classList.add("hidden");
    document.getElementById("appView").classList.remove("hidden");
    document.getElementById("adminNav").classList.remove("hidden");
    openTab(location.hash.replace("#", "") || "products");
  }

  function openTab(name) {
    const tabs = ["products", "settings", "feedback", "orders"];
    const current = tabs.includes(name) ? name : "products";
    tabs.forEach((t) => document.getElementById(`tab-${t}`).classList.toggle("hidden", t !== current));
    document.querySelectorAll("[data-tab]").forEach((a) => a.style.fontWeight = a.dataset.tab === current ? "800" : "500");
    if (current === "products") loadProducts();
    if (current === "settings") loadSettings();
    if (current === "feedback") loadFeedback();
    if (current === "orders") loadOrders();
  }

  // ---------- Produkte ----------
  async function loadProducts() {
    try {
      products = await adminApi("/admin/products");
      const rows = document.getElementById("productRows");
      if (!products.length) {
        rows.innerHTML = '<tr><td colspan="7" class="muted">Noch keine Produkte. Lege das erste Produkt an.</td></tr>';
        return;
      }
      rows.innerHTML = products.map((p, i) => `
        <tr>
          <td>${p.imageUrl ? `<img src="${esc(p.imageUrl)}" alt="" style="width:56px;height:42px;object-fit:cover;border-radius:8px">` : '<span class="muted">–</span>'}</td>
          <td><b>${esc(p.name)}</b><div class="muted small">${esc(p.category || "")}${p.options?.groups?.length ? " · " + p.options.groups.length + " Optionsgruppe(n)" : ""}</div></td>
          <td>${esc(p.unit)}</td>
          <td class="num">${money.format(p.price)}</td>
          <td>${p.sortOrder}</td>
          <td>${p.active ? '<span class="badge" style="background:var(--ok-soft);color:var(--ok)">aktiv</span>' : '<span class="badge">inaktiv</span>'}</td>
          <td style="white-space:nowrap;text-align:right">
            <button class="btn small" data-edit="${i}">Bearbeiten</button>
            <button class="btn small" data-toggle="${i}">${p.active ? "Deaktivieren" : "Aktivieren"}</button>
          </td>
        </tr>`).join("");
      rows.querySelectorAll("[data-edit]").forEach((b) => b.addEventListener("click", () => openProduct(products[Number(b.dataset.edit)])));
      rows.querySelectorAll("[data-toggle]").forEach((b) => b.addEventListener("click", () => toggleProduct(products[Number(b.dataset.toggle)])));
    } catch (err) {
      toast(err.message, true);
    }
  }

  function toBody(p, overrides = {}) {
    return {
      name: p.name, description: p.description || "", unit: p.unit, price: Number(p.price),
      category: p.category || "", sortOrder: p.sortOrder ?? 0, active: p.active,
      options: p.options || { groups: [] }, ...overrides,
    };
  }

  async function toggleProduct(p) {
    try {
      await adminApi(`/admin/products/${p.id}`, { method: "PUT", body: toBody(p, { active: !p.active }) });
      toast(p.active ? "Produkt deaktiviert" : "Produkt aktiviert");
      loadProducts();
    } catch (err) {
      toast(err.message, true);
    }
  }

  function openProduct(p) {
    editing = p || null;
    const form = document.getElementById("productForm");
    form.reset();
    document.getElementById("productTitle").textContent = p ? "Produkt bearbeiten" : "Neues Produkt";
    form.id.value = p?.id || "";
    form.name.value = p?.name || "";
    form.description.value = p?.description || "";
    form.unit.value = p?.unit || "Stück";
    form.price.value = p ? String(Number(p.price)).replace(".", ",") : "";
    form.category.value = p?.category || "";
    form.sortOrder.value = p?.sortOrder ?? 0;
    form.active.checked = p ? p.active : true;
    document.getElementById("groups").innerHTML = "";
    (p?.options?.groups || []).forEach((g) => addGroup(g));
    renderImage(p?.imageUrl);
    document.getElementById("productDialog").showModal();
  }

  function renderImage(url) {
    document.getElementById("imagePreview").innerHTML = url
      ? `<img src="${esc(url)}" alt="" style="width:160px;border-radius:12px">`
      : "Noch kein Bild.";
  }

  function addGroup(g = { id: "", label: "", type: "single", required: false, values: [] }) {
    const wrap = document.createElement("div");
    wrap.className = "panel group";
    wrap.style.padding = "14px";
    wrap.innerHTML = `
      <div class="info-grid" style="gap:10px">
        <label class="field">Bezeichnung <input type="text" data-k="label" value="${esc(g.label)}" placeholder="Sauce"></label>
        <label class="field">ID <small>nur a–z, 0–9, -</small><input type="text" data-k="id" value="${esc(g.id)}" placeholder="sauce"></label>
        <label class="field">Auswahl
          <select data-k="type">
            <option value="single" ${g.type !== "multi" ? "selected" : ""}>Eine Auswahl</option>
            <option value="multi" ${g.type === "multi" ? "selected" : ""}>Mehrere Auswahlen</option>
          </select>
        </label>
        <label class="field" style="flex-direction:row;align-items:center;gap:8px"><input type="checkbox" data-k="required" ${g.required ? "checked" : ""} style="width:auto"> Pflichtauswahl</label>
      </div>
      <label class="field" style="margin-top:8px">Auswahlwerte <textarea data-k="values" placeholder="Ketchup&#10;Knoblauch;0,50">${esc((g.values || []).map((v) => Number(v.priceDelta) ? `${v.label};${String(Number(v.priceDelta)).replace(".", ",")}` : v.label).join("\n"))}</textarea></label>
      <div style="text-align:right;margin-top:8px"><button type="button" class="btn small danger" data-remove>Gruppe entfernen</button></div>`;
    wrap.querySelector("[data-remove]").addEventListener("click", () => wrap.remove());
    document.getElementById("groups").appendChild(wrap);
  }

  function readGroups() {
    return [...document.querySelectorAll("#groups .group")].map((wrap) => {
      const get = (k) => wrap.querySelector(`[data-k="${k}"]`);
      const values = get("values").value.split("\n").map((l) => l.trim()).filter(Boolean).map((line) => {
        const [label, delta] = line.split(";");
        return { label: label.trim(), priceDelta: Number((delta || "0").replace(",", ".").trim()) || 0 };
      });
      return {
        id: get("id").value.trim().toLowerCase(),
        label: get("label").value.trim(),
        type: get("type").value,
        required: get("required").checked,
        values,
      };
    });
  }

  async function saveProduct(e) {
    e.preventDefault();
    const form = e.target;
    const priceText = form.price.value.replace(",", ".").trim();
    const price = Number(priceText);
    if (!Number.isFinite(price) || price < 0) {
      toast("Preis ungültig", true);
      return;
    }
    const body = {
      name: form.name.value.trim(),
      description: form.description.value.trim(),
      unit: form.unit.value.trim(),
      price,
      category: form.category.value.trim(),
      sortOrder: Number(form.sortOrder.value) || 0,
      active: form.active.checked,
      options: { groups: readGroups() },
    };
    try {
      if (form.id.value) {
        await adminApi(`/admin/products/${form.id.value}`, { method: "PUT", body });
      } else {
        const created = await adminApi("/admin/products", { method: "POST", body });
        form.id.value = created.id;
        editing = created;
        document.getElementById("productTitle").textContent = "Produkt bearbeiten";
      }
      toast("Produkt gespeichert");
      await loadProducts();
      if (!form.id.value) return;
      document.getElementById("productDialog").close();
    } catch (err) {
      toast(err.message, true);
    }
  }

  async function uploadImage() {
    const form = document.getElementById("productForm");
    const file = document.getElementById("imageInput").files[0];
    if (!form.id.value) {
      toast("Erst das Produkt speichern", true);
      return;
    }
    if (!file) {
      toast("Bitte eine Datei wählen", true);
      return;
    }
    const data = new FormData();
    data.append("file", file);
    try {
      const res = await fetch(`/api/admin/products/${form.id.value}/image`, {
        method: "POST",
        headers: { Authorization: `Bearer ${token}` },
        body: data,
      });
      const text = await res.text();
      const json = text ? JSON.parse(text) : {};
      if (!res.ok) throw new Error(json.error || `Fehler ${res.status}`);
      renderImage(json.imageUrl);
      document.getElementById("imageInput").value = "";
      toast("Bild gespeichert");
      loadProducts();
    } catch (err) {
      toast(err.message, true);
    }
  }

  // ---------- Einstellungen ----------
  async function loadSettings() {
    try {
      const s = await adminApi("/admin/settings");
      const form = document.getElementById("settingsForm");
      const active = (s.order_days || "").split(",").map((x) => x.trim());
      document.getElementById("dayBoxes").innerHTML = DAYS.map(([key, label]) => `
        <label class="opt" style="min-width:64px;justify-content:center">
          <input type="checkbox" name="day" value="${key}" ${active.includes(key) ? "checked" : ""}>${label}
        </label>`).join("");
      form.order_cutoff.value = s.order_cutoff || "11:30";
      form.order_mode.value = s.order_mode || "auto";
      for (const key of ["intro_text", "payment_text", "price_note", "shop_name", "shop_address", "contact_name", "contact_email"]) {
        form[key].value = s[key] || "";
      }
    } catch (err) {
      toast(err.message, true);
    }
  }

  async function saveSettings(e) {
    e.preventDefault();
    const form = e.target;
    const days = [...document.querySelectorAll('input[name="day"]:checked')].map((i) => i.value).join(",");
    if (!days) {
      toast("Mindestens ein Liefertag wählen", true);
      return;
    }
    const body = {
      order_days: days,
      order_cutoff: form.order_cutoff.value,
      order_mode: form.order_mode.value,
    };
    for (const key of ["intro_text", "payment_text", "price_note", "shop_name", "shop_address", "contact_name", "contact_email"]) {
      body[key] = form[key].value;
    }
    try {
      await adminApi("/admin/settings", { method: "PUT", body });
      toast("Einstellungen gespeichert");
    } catch (err) {
      toast(err.message, true);
    }
  }

  // ---------- Rückmeldungen & Bestellungen ----------
  async function loadFeedback() {
    try {
      const list = await adminApi("/admin/feedback");
      const box = document.getElementById("feedbackList");
      if (!list.length) {
        box.innerHTML = '<p class="empty">Keine Rückmeldungen.</p>';
        return;
      }
      box.innerHTML = list.map((f) => `
        <div class="item" style="${f.handled ? "opacity:.6" : ""}">
          <div class="head">
            <b>${f.type === "PRODUCT_REQUEST" ? "Produktwunsch" : "Preisabweichung"} · ${esc(f.authorName || "anonym")}</b>
            <span class="muted small">${esc(new Date(f.createdAt).toLocaleString("de-DE"))}</span>
          </div>
          <div>${esc(f.message)}</div>
          <div><button class="btn small" data-h="${f.id}" data-v="${!f.handled}">${f.handled ? "Wieder öffnen" : "Als erledigt markieren"}</button></div>
        </div>`).join("");
      box.querySelectorAll("[data-h]").forEach((b) => b.addEventListener("click", async () => {
        try {
          await adminApi(`/admin/feedback/${b.dataset.h}/handled`, { method: "POST", body: { handled: b.dataset.v === "true" } });
          loadFeedback();
        } catch (err) {
          toast(err.message, true);
        }
      }));
    } catch (err) {
      toast(err.message, true);
    }
  }

  async function loadOrders() {
    try {
      const list = await adminApi("/admin/orders");
      const total = list.reduce((s, o) => s + Number(o.total), 0);
      document.getElementById("ordersMeta").textContent = `${list.length} Bestellung(en) · ${money.format(total)}`;
      document.getElementById("ordersList").innerHTML = list.length ? list.map((o) => `
        <div class="item">
          <div class="head"><b>${esc(o.customerName)}</b><span>${money.format(o.total)}</span></div>
          <div class="muted small">${o.items.map((i) => `${i.quantity}× ${esc(i.productName)}${i.options.length ? " (" + esc(i.options.map((x) => x.valueLabel).join(", ")) + ")" : ""}`).join(" · ")}</div>
        </div>`).join("") : '<p class="empty">Heute noch keine Bestellung.</p>';
    } catch (err) {
      toast(err.message, true);
    }
  }

  // ---------- Start ----------
  async function init() {
    document.getElementById("loginBtn").addEventListener("click", () => login().catch((e) => toast(e.message, true)));
    document.getElementById("logoutBtn").addEventListener("click", logout);
    document.getElementById("newProductBtn").addEventListener("click", () => openProduct(null));
    document.getElementById("productForm").addEventListener("submit", saveProduct);
    document.getElementById("cancelBtn").addEventListener("click", () => document.getElementById("productDialog").close());
    document.getElementById("addGroupBtn").addEventListener("click", () => addGroup());
    document.getElementById("uploadBtn").addEventListener("click", uploadImage);
    document.getElementById("settingsForm").addEventListener("submit", saveSettings);
    window.addEventListener("hashchange", () => openTab(location.hash.replace("#", "")));

    try {
      if (new URLSearchParams(location.search).has("code")) {
        await handleCallback();
      } else {
        token = loadToken();
      }
    } catch (err) {
      showLogin(err.message);
      return;
    }
    if (!token) {
      // Keine Zwischenseite: direkt zur Keycloak-Anmeldung
      login().catch((e) => showLogin(e.message));
      return;
    }
    try {
      const me = await adminApi("/admin/me");
      document.getElementById("loginMsg").textContent = "";
      showApp();
      toast(`Angemeldet als ${me.name || me.username}`);
    } catch (err) {
      showLogin(err.message);
    }
  }

  init();
})();
