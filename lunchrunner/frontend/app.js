// Bestellseite: Namenserkennung, Sortiment, Warenkorb, Heute-Liste, Einkaufsliste, Rückmeldungen.
(() => {
  const { money, esc, api, toast, optionsText, priceOf, todayBerlin } = LR;
  const CART_KEY = "lr_cart";
  const state = {
    products: [],
    settings: {},
    window: null,
    identity: null,
    mine: null,
    orders: [],
    summary: null,
    cart: loadCart(),
    hydrated: false,
    busy: false,
  };
  const byId = (id) => state.products.find((p) => p.id === id);

  function loadCart() {
    try { return JSON.parse(localStorage.getItem(CART_KEY) || "[]"); } catch { return []; }
  }
  function saveCart() {
    localStorage.setItem(CART_KEY, JSON.stringify(state.cart));
  }

  // ---------- Laden ----------
  async function loadStatic() {
    const [products, settings] = await Promise.all([api("/products"), api("/settings")]);
    state.products = products;
    state.settings = settings;
    renderTexts();
    popular = await api("/products/popular?days=30&limit=8").catch(() => []);
    renderProducts();
  }

  async function loadIdentity() {
    state.identity = await api("/identity");
    if (!state.identity.known) openNameDialog(state.identity.suggestion);
    renderUser();
  }

  async function refresh() {
    try {
      const [win, orders, summary, mine] = await Promise.all([
        api("/window"),
        api("/orders"),
        api("/orders/summary"),
        state.identity?.known ? api("/orders/mine") : Promise.resolve(null),
      ]);
      state.window = win;
      state.orders = orders;
      state.summary = summary;
      state.mine = mine;
      if (mine && !state.hydrated) {
        // Eigene Bestellung in den Warenkorb laden, damit sie geändert werden kann
        if (state.cart.length === 0) {
          state.cart = mine.items.map((i) => ({
            productId: i.productId,
            quantity: i.quantity,
            selections: selectionsFrom(i.options),
          }));
          saveCart();
        }
        state.hydrated = true;
      }
      if (!mine) state.hydrated = false;
      renderAll();
    } catch (err) {
      console.error(err);
    }
  }

  function selectionsFrom(options) {
    const out = {};
    for (const o of options || []) {
      (out[o.groupId] ||= []).push(o.valueLabel);
    }
    return out;
  }

  // ---------- Texte & Status ----------
  function renderTexts() {
    const s = state.settings;
    document.getElementById("introText").textContent = s.intro_text || "";
    document.getElementById("paymentText").textContent = s.payment_text || "";
    document.getElementById("priceNote").textContent = s.price_note || "";
    document.getElementById("shopName").textContent = s.shop_name || "Lieferservice";
    document.getElementById("shopAddress").textContent = s.shop_address || "";
  }

  function renderStatus() {
    const pill = document.getElementById("windowPill");
    const w = state.window;
    if (!w) return;
    pill.className = `pill ${w.open ? "open" : "closed"}`;
    pill.textContent = w.open ? "Bestellung offen" : "Geschlossen";
    const days = w.days?.length ? w.days.join(" & ") : "";
    document.getElementById("heroTitle").textContent = days ? `Mittagessen am ${days}` : "Mittagessen bestellen";
    pill.title = w.message;
    document.getElementById("cartNote").classList.toggle("hidden", w.open);
    document.getElementById("cartNote").textContent = w.message;
  }

  function renderUser() {
    const id = state.identity;
    const cartUser = document.getElementById("cartUser");
    cartUser.textContent = id?.known ? `Bestellt als ${id.name}` : "Bitte zuerst deinen Namen angeben.";
  }

  // ---------- Sortiment ----------
  const FAV_KEY = "lr_favs";
  let popular = [];
  let query = "";
  let category = "Alle";

  function favs() {
    try { return JSON.parse(localStorage.getItem(FAV_KEY) || "[]"); } catch { return []; }
  }
  function isFav(id) {
    return favs().includes(id);
  }
  function toggleFav(id) {
    const list = favs();
    const i = list.indexOf(id);
    if (i >= 0) list.splice(i, 1); else list.push(id);
    localStorage.setItem(FAV_KEY, JSON.stringify(list));
    renderProducts();
  }

  function renderProducts() {
    const wrap = document.getElementById("products");
    if (!state.products.length) {
      wrap.innerHTML = '<div class="panel empty">Noch keine Produkte im Sortiment.</div>';
      return;
    }
    const q = query.trim().toLowerCase();
    const matches = (p) => (category === "Alle" || p.category === category) && (!q || [p.name, p.category, p.unit, p.description]
      .some((x) => String(x || "").toLowerCase().includes(q)));
    const filtered = state.products.filter(matches);
    renderChips();
    const favItems = state.products.filter((p) => isFav(p.id));
    const popItems = popular.map((r) => byId(r.productId)).filter(Boolean).slice(0, 8);
    const shelf = (title, hint, items) => items.length
      ? `<section class="shelf"><div class="shelf-head"><h3>${title}</h3><span class="muted small">${hint}</span></div><div class="products">${items.map((p) => productCard(p)).join("")}</div></section>`
      : "";
    const top = q || category !== "Alle" ? "" :
      shelf("♥ Meine Favoriten", "nur auf diesem Gerät", favItems) +
      shelf("Meist bestellt", "letzte 30 Tage", popItems);
    const title = q ? `Treffer für „${esc(query.trim())}“` : (category === "Alle" ? "Alle Produkte" : esc(category));
    const grid = filtered.length
      ? filtered.map((p) => productCard(p)).join("")
      : '<div class="panel empty" style="grid-column:1/-1">Nichts gefunden. Fehlt ein Produkt? Unten kannst du einen Wunsch melden.</div>';
    wrap.innerHTML = `${top}
      <section class="shelf">
        <div class="shelf-head"><h3>${title}</h3><span class="muted small">${filtered.length} von ${state.products.length}</span></div>
        <div class="products">${grid}</div>
      </section>`;
    bindCards(wrap);
  }

  // Kategorie-Chips mit Anzahl; Reihenfolge wie im Sortiment
  function renderChips() {
    const box = document.getElementById("catChips");
    if (!box) return;
    const counts = new Map();
    state.products.forEach((p) => { if (p.category) counts.set(p.category, (counts.get(p.category) || 0) + 1); });
    const chips = [["Alle", state.products.length], ...[...counts.entries()]];
    box.innerHTML = chips.map(([name, n]) =>
      `<button type="button" class="chip${name === category ? " on" : ""}" data-cat="${esc(name)}" aria-pressed="${name === category}">${esc(name)}<small>${n}</small></button>`
    ).join("");
  }

  function bindChips() {
    document.getElementById("catChips").addEventListener("click", (e) => {
      const btn = e.target.closest("button[data-cat]");
      if (!btn) return;
      category = btn.dataset.cat;
      renderProducts();
    });
  }

  function bindCards(root) {
    root.querySelectorAll("article.card").forEach((card) => {
      card.addEventListener("input", () => updateCardPrice(card));
      card.addEventListener("change", () => updateCardPrice(card));
      card.querySelector(".qty-minus").addEventListener("click", () => changeQty(card, -1));
      card.querySelector(".qty-plus").addEventListener("click", () => changeQty(card, +1));
      card.querySelector(".add-btn").addEventListener("click", () => addToCart(card));
      card.querySelector("[data-fav]").addEventListener("click", () => toggleFav(card.dataset.id));
      updateCardPrice(card);
    });
  }

  function productCard(p) {
    const fav = isFav(p.id);
    // Eindeutiger Name je Karte: sonst teilen sich Favoriten-, Meist- und Gesamtliste eine Radio-Gruppe
    const uid = Math.random().toString(36).slice(2, 8);
    const media = p.imageUrl
      ? `<img src="${esc(p.imageUrl)}" alt="${esc(p.name)}" loading="lazy">`
      : "🥗";
    const groups = (p.options?.groups || []).map((g) => {
      const type = g.type === "multi" ? "checkbox" : "radio";
      const inputs = g.values.map((v) => `
        <label class="opt">
          <span><input type="${type}" name="g-${uid}-${esc(g.id)}" value="${esc(v.label)}" data-group="${esc(g.id)}">${esc(v.label)}</span>
          <span class="delta">${Number(v.priceDelta) > 0 ? "+" + money.format(v.priceDelta) : ""}</span>
        </label>`).join("");
      return `<fieldset class="opt-group"><legend>${esc(g.label)}${g.required ? '<span class="req">*</span>' : ""}</legend>${inputs}</fieldset>`;
    }).join("");
    return `
      <article class="card" data-id="${esc(p.id)}">
        <div class="media">${media}
          <button type="button" class="fav-btn${fav ? " on" : ""}" data-fav aria-pressed="${fav}" aria-label="Als Favorit markieren">${fav ? "♥" : "♡"}</button>
        </div>
        <div class="body">
          <div class="title"><h3>${esc(p.name)}</h3><span class="price">${money.format(p.price)}</span></div>
          <div class="meta">${esc(p.unit)}${p.category ? " · " + esc(p.category) : ""}</div>
          ${groups}
          <div class="add-row">
            <div class="qty-row">
              <div class="stepper">
                <button type="button" class="qty-minus" aria-label="weniger">−</button>
                <span class="qty">1</span>
                <button type="button" class="qty-plus" aria-label="mehr">+</button>
              </div>
              <span class="line-price">${money.format(p.price)}</span>
            </div>
            <button type="button" class="btn primary add-btn">+ Hinzufügen</button>
          </div>
        </div>
      </article>`;
  }

  function readCard(card) {
    const product = byId(card.dataset.id);
    const selections = {};
    card.querySelectorAll("input:checked").forEach((input) => {
      (selections[input.dataset.group] ||= []).push(input.value);
    });
    const quantity = Number(card.querySelector(".qty").textContent);
    return { product, selections, quantity };
  }

  function updateCardPrice(card) {
    const { product, selections, quantity } = readCard(card);
    if (!product) return;
    const { line } = priceOf(product, selections, quantity);
    card.querySelector(".line-price").textContent = money.format(line);
  }

  function changeQty(card, delta) {
    const span = card.querySelector(".qty");
    const next = Math.min(20, Math.max(1, Number(span.textContent) + delta));
    span.textContent = next;
    updateCardPrice(card);
  }

  function addToCart(card) {
    const { product, selections, quantity } = readCard(card);
    if (!product) return;
    const missing = (product.options?.groups || []).find((g) => g.required && !(selections[g.id]?.length));
    if (missing) {
      toast(`Bitte wähle: ${missing.label}`, true);
      return;
    }
    const key = JSON.stringify([product.id, sortedSelections(selections)]);
    const existing = state.cart.find((c) => JSON.stringify([c.productId, sortedSelections(c.selections)]) === key);
    if (existing) {
      existing.quantity = Math.min(20, existing.quantity + quantity);
    } else {
      state.cart.push({ productId: product.id, quantity, selections });
    }
    saveCart();
    renderCart();
    toast(`${quantity}× ${product.name} im Warenkorb`);
  }

  function sortedSelections(sel) {
    return Object.keys(sel).sort().map((k) => [k, [...sel[k]].sort()]);
  }

  // ---------- Warenkorb ----------
  function cartTotals() {
    let total = 0;
    const lines = state.cart.map((c, index) => {
      const product = byId(c.productId);
      if (!product) return null;
      const { unit, line } = priceOf(product, c.selections, c.quantity);
      total += line;
      return { index, product, c, unit, line };
    }).filter(Boolean);
    return { lines, total: Math.round(total * 100) / 100 };
  }

  function renderCart() {
    const { lines, total } = cartTotals();
    const wrap = document.getElementById("cartLines");
    if (!lines.length) {
      wrap.innerHTML = '<p class="empty">Noch nichts ausgewählt.</p>';
    } else {
      wrap.innerHTML = lines.map(({ index, product, c, line }) => {
        const opts = Object.values(c.selections).flat().join(", ");
        return `
        <div class="cart-line">
          <div>
            <div><b>${esc(product.name)}</b> <span class="muted small">${esc(product.unit)}</span></div>
            ${opts ? `<div class="opts">${esc(opts)}</div>` : ""}
          </div>
          <div class="right">
            <b>${money.format(line)}</b>
            <div style="display:flex;gap:6px;align-items:center">
              <div class="stepper">
                <button type="button" data-act="dec" data-i="${index}" aria-label="weniger">−</button>
                <span>${c.quantity}</span>
                <button type="button" data-act="inc" data-i="${index}" aria-label="mehr">+</button>
              </div>
              <button type="button" class="btn small danger" data-act="rm" data-i="${index}" aria-label="entfernen">✕</button>
            </div>
          </div>
        </div>`;
      }).join("");
      wrap.querySelectorAll("button[data-act]").forEach((b) => b.addEventListener("click", () => cartAction(b.dataset.act, Number(b.dataset.i))));
    }
    document.getElementById("cartTotal").textContent = money.format(total);
    const bar = document.getElementById("cartBar");
    if (bar) {
      const count = lines.reduce((sum, l) => sum + l.c.quantity, 0);
      bar.classList.toggle("hidden", !lines.length);
      document.getElementById("cbCount").textContent = `${count} Artikel`;
      document.getElementById("cbTotal").textContent = money.format(total);
    }
    const mine = !!state.mine;
    document.getElementById("cartTitle").textContent = mine ? "Deine Bestellung" : "Dein Warenkorb";
    document.getElementById("mineBadge").classList.toggle("hidden", !mine);
    const submit = document.getElementById("submitBtn");
    submit.textContent = mine ? "Änderung speichern" : "Bestellung absenden";
    submit.disabled = !lines.length || !state.window?.open || !state.identity?.known || state.busy;
    document.getElementById("deleteBtn").classList.toggle("hidden", !mine);
    document.getElementById("clearBtn").classList.toggle("hidden", mine || !lines.length);
  }

  function cartAction(act, i) {
    const item = state.cart[i];
    if (!item) return;
    if (act === "inc") item.quantity = Math.min(20, item.quantity + 1);
    if (act === "dec") item.quantity = Math.max(1, item.quantity - 1);
    if (act === "rm") state.cart.splice(i, 1);
    saveCart();
    renderCart();
  }

  function payload() {
    return {
      items: state.cart.map((c) => ({
        productId: c.productId,
        quantity: c.quantity,
        options: Object.entries(c.selections)
          .filter(([, v]) => v.length)
          .map(([groupId, values]) => ({ groupId, values })),
      })),
    };
  }

  async function submit() {
    if (state.busy) return;
    state.busy = true;
    renderCart();
    try {
      if (state.mine) {
        const updated = await api(`/orders/${state.mine.id}`, { method: "PUT", body: payload() });
        state.mine = updated;
        toast("Bestellung geändert");
      } else {
        const created = await api("/orders", { method: "POST", body: payload() });
        state.mine = created;
        toast("Bestellung abgeschickt");
      }
      state.cart = [];
      state.hydrated = false;
      saveCart();
      await refresh();
    } catch (err) {
      toast(err.message, true);
    } finally {
      state.busy = false;
      renderCart();
    }
  }

  async function removeOrder() {
    if (!state.mine || !confirm("Deine Bestellung wirklich löschen?")) return;
    try {
      await api(`/orders/${state.mine.id}`, { method: "DELETE" });
      state.mine = null;
      state.cart = [];
      state.hydrated = false;
      saveCart();
      toast("Bestellung gelöscht");
      await refresh();
    } catch (err) {
      toast(err.message, true);
    }
  }

  // ---------- Heute bestellt ----------
  function renderOrders() {
    const list = document.getElementById("orders");
    const { orders } = state;
    const total = orders.reduce((sum, o) => sum + Number(o.total), 0);
    document.getElementById("ordersSummary").textContent =
      `${orders.length} Bestellung${orders.length === 1 ? "" : "en"} · ${money.format(total)}`;
    if (!orders.length) {
      list.innerHTML = '<p class="empty">Heute noch keine Bestellung.</p>';
      return;
    }
    list.innerHTML = orders.map((o) => `
      <div class="item${o.mine ? " mine" : ""}">
        <div class="head"><b>${esc(o.customerName)} ${o.mine ? '<span class="badge">Du</span>' : ""}</b><span>${money.format(o.total)}</span></div>
        <div class="muted small">${o.items.map((i) => `${i.quantity}× ${esc(i.productName)}${i.options.length ? " (" + esc(optionsText(i.options)) + ")" : ""}`).join(" · ")}</div>
      </div>`).join("");
  }

  // ---------- Einkaufsliste ----------
  function renderSummary() {
    const box = document.getElementById("summary");
    const s = state.summary;
    if (!s || !s.rows.length) {
      box.innerHTML = '<p class="empty">Noch nichts zu kaufen.</p>';
      return;
    }
    box.innerHTML = `
      <table class="summary">
        <thead><tr><th class="num">Menge</th><th>Produkt</th><th>Optionen</th><th class="num">Summe</th></tr></thead>
        <tbody>${s.rows.map((r) => `
          <tr><td class="num"><b>${r.quantity}×</b></td><td>${esc(r.productName)} <span class="muted small">${esc(r.unit)}</span></td>
          <td class="muted">${esc(r.optionsText) || "–"}</td><td class="num">${money.format(r.total)}</td></tr>`).join("")}
        </tbody>
        <tfoot><tr><th colspan="3">Gesamt · ${s.orderCount} Bestellung(en), ${s.itemCount} Artikel</th><th class="num">${money.format(s.total)}</th></tr></tfoot>
      </table>`;
  }

  function shoppingText() {
    const s = state.summary;
    if (!s || !s.rows.length) return "";
    const lines = s.rows.map((r) => `${r.quantity}× ${r.productName}${r.optionsText ? " (" + r.optionsText + ")" : ""}`);
    return `Lunchrunner ${todayBerlin()}\n${lines.join("\n")}\nGesamt: ${money.format(s.total)}`;
  }

  // ---------- Namensdialog ----------
  let suggestion = null;
  function openNameDialog(sugg) {
    suggestion = sugg || null;
    const dlg = document.getElementById("nameDialog");
    const box = document.getElementById("suggestBox");
    const field = document.getElementById("nameField");
    const input = document.getElementById("nameInput");
    input.value = state.identity?.name || "";
    if (suggestion) {
      document.getElementById("suggestText").innerHTML = `Bist du <b>${esc(suggestion)}</b>?`;
      box.classList.remove("hidden");
      field.classList.add("hidden");
      document.getElementById("nameTitle").textContent = "Willkommen zurück";
      document.getElementById("nameHint").textContent = "Wir kennen dein Netzwerk. Bestätige deinen Namen oder gib einen anderen an.";
    } else {
      box.classList.add("hidden");
      field.classList.remove("hidden");
      document.getElementById("nameTitle").textContent = state.identity?.known ? "Name ändern" : "Wie heißt du?";
      document.getElementById("nameHint").textContent = "Damit wir deine Bestellung zuordnen können.";
    }
    dlg.showModal();
    if (!suggestion) setTimeout(() => input.focus(), 50);
  }

  async function saveName(name) {
    try {
      state.identity = await api("/identity", { method: "PUT", body: { name } });
      document.getElementById("nameDialog").close();
      renderUser();
      renderCart();
      await refresh();
    } catch (err) {
      toast(err.message, true);
    }
  }

  // ---------- Rückmeldungen ----------
  async function sendFeedback(form, type) {
    const message = new FormData(form).get("message");
    try {
      await api("/feedback", { method: "POST", body: { type, message } });
      form.reset();
      toast("Danke, wir kümmern uns darum.");
    } catch (err) {
      toast(err.message, true);
    }
  }

  // ---------- Alles rendern ----------
  function renderAll() {
    renderStatus();
    renderUser();
    renderCart();
    renderOrders();
    renderSummary();
  }

  function bind() {
    bindChips();
    initCarousel();
    bindLucky();
    document.getElementById("submitBtn").addEventListener("click", submit);
    document.getElementById("deleteBtn").addEventListener("click", removeOrder);
    document.getElementById("clearBtn").addEventListener("click", () => {
      state.cart = [];
      saveCart();
      renderCart();
    });
    document.getElementById("changeNameBtn").addEventListener("click", () => openNameDialog(null));
    document.getElementById("productSearch").addEventListener("input", (e) => { query = e.target.value; renderProducts(); });
    document.getElementById("cbOpen").addEventListener("click", () => document.getElementById("cart").scrollIntoView({ behavior: "smooth", block: "start" }));
    document.getElementById("nameForm").addEventListener("submit", (e) => {
      e.preventDefault();
      saveName(document.getElementById("nameInput").value.trim());
    });
    document.getElementById("suggestYes").addEventListener("click", () => saveName(suggestion));
    document.getElementById("suggestNo").addEventListener("click", () => {
      suggestion = null;
      openNameDialog(null);
    });
    document.getElementById("nameCancel").addEventListener("click", () => document.getElementById("nameDialog").close());
    document.getElementById("requestForm").addEventListener("submit", (e) => { e.preventDefault(); sendFeedback(e.target, "PRODUCT_REQUEST"); });
    document.getElementById("deviationForm").addEventListener("submit", (e) => { e.preventDefault(); sendFeedback(e.target, "PRICE_DEVIATION"); });
    document.getElementById("printBtn").addEventListener("click", () => window.print());
    document.getElementById("copyBtn").addEventListener("click", async () => {
      try {
        await navigator.clipboard.writeText(shoppingText());
        toast("Einkaufsliste kopiert");
      } catch {
        toast("Kopieren nicht möglich", true);
      }
    });
  }

  // ---------- Stimmen-Karussell ----------
  function initCarousel() {
    const track = document.getElementById("carTrack");
    if (!track) return;
    const slides = [...track.querySelectorAll(".car-slide")];
    const dots = document.getElementById("carDots");
    let idx = 0;
    let timer = null;
    dots.innerHTML = slides.map((_, i) => `<button type="button" aria-label="Stimme ${i + 1}"></button>`).join("");
    const paintDots = () => [...dots.children].forEach((d, k) => d.classList.toggle("on", k === idx));
    const go = (i) => {
      idx = (i + slides.length) % slides.length;
      track.scrollTo({ left: slides[idx].offsetLeft, behavior: "smooth" });
      paintDots();
    };
    [...dots.children].forEach((d, i) => d.addEventListener("click", () => go(i)));
    document.getElementById("carPrev").addEventListener("click", () => go(idx - 1));
    document.getElementById("carNext").addEventListener("click", () => go(idx + 1));
    const stop = () => clearInterval(timer);
    const start = () => { stop(); timer = setInterval(() => go(idx + 1), 6500); };
    track.addEventListener("pointerenter", stop);
    track.addEventListener("pointerleave", start);
    track.addEventListener("scroll", () => {
      const step = slides[1] ? slides[1].offsetLeft - slides[0].offsetLeft : track.clientWidth;
      const near = Math.round(track.scrollLeft / step);
      if (near !== idx && near >= 0 && near < slides.length) { idx = near; paintDots(); }
    }, { passive: true });
    paintDots();
    if (!window.matchMedia("(prefers-reduced-motion: reduce)").matches) start();
  }

  // ---------- I'm Feeling Lucky (Case-Opening) ----------
  const WIN_INDEX = 40, STRIP_LEN = 50, SPIN_MS = 5200;
  const RARITY = [
    { name: "Common", color: "#9aa3b5" },
    { name: "Uncommon", color: "#22c55e" },
    { name: "Rare", color: "#3b82f6" },
    { name: "Epic", color: "#a855f7" },
    { name: "Legendary", color: "#f59e0b" },
    { name: "Mythic", color: "#ef4444" },
  ];
  const rarityOf = (price) => {
    const p = Number(price);
    return p < 1 ? 0 : p < 2 ? 1 : p < 3 ? 2 : p < 4.5 ? 3 : p < 6 ? 4 : 5;
  };
  let luckyAudio = null;
  let luckyMuted = localStorage.getItem("lr_mute") === "1";
  let luckyRaf = 0, luckyGuard = 0, luckyPicked = null, luckySpinning = false, luckyLastIdx = -1;

  function sound(kind) {
    if (luckyMuted) return;
    try {
      luckyAudio ||= new (window.AudioContext || window.webkitAudioContext)();
      if (luckyAudio.state === "suspended") luckyAudio.resume();
      const t0 = luckyAudio.currentTime;
      const tone = (freq, start, dur, type, vol) => {
        const o = luckyAudio.createOscillator();
        const g = luckyAudio.createGain();
        o.type = type;
        o.frequency.value = freq;
        g.gain.setValueAtTime(vol, t0 + start);
        g.gain.exponentialRampToValueAtTime(0.0001, t0 + start + dur);
        o.connect(g);
        g.connect(luckyAudio.destination);
        o.start(t0 + start);
        o.stop(t0 + start + dur + 0.02);
      };
      if (kind === "open") {
        const o = luckyAudio.createOscillator();
        const g = luckyAudio.createGain();
        o.type = "sawtooth";
        o.frequency.setValueAtTime(160, t0);
        o.frequency.exponentialRampToValueAtTime(1300, t0 + 0.6);
        g.gain.setValueAtTime(0.0001, t0);
        g.gain.exponentialRampToValueAtTime(0.12, t0 + 0.08);
        g.gain.exponentialRampToValueAtTime(0.0001, t0 + 0.72);
        o.connect(g);
        g.connect(luckyAudio.destination);
        o.start(t0);
        o.stop(t0 + 0.75);
      }
      if (kind === "tick") tone(1500, 0, 0.035, "square", 0.04);
      if (kind === "win") [523.25, 659.25, 783.99, 1046.5, 1318.5].forEach((f, i) => tone(f, i * 0.08, 0.3, "triangle", 0.16));
    } catch { /* ohne Audio bleibt die Animation stumm */ }
  }

  // Kiste zeigen: jede Runde beginnt mit einer geschlossenen Kiste
  function showLuckyBox() {
    if (!state.products.length) return;
    const dlg = document.getElementById("luckyDialog");
    cancelAnimationFrame(luckyRaf);
    clearTimeout(luckyGuard);
    luckySpinning = false;
    luckyPicked = null;
    document.getElementById("luckyBox").classList.remove("opening");
    renderLuckyPick();
    document.getElementById("luckyPick").classList.remove("hidden");
    const stage = document.getElementById("luckyBoxStage");
    stage.classList.remove("leaving");
    stage.classList.add("hidden");
    const win = document.getElementById("luckyWindow");
    win.classList.add("hidden");
    win.classList.remove("fade-in");
    document.getElementById("luckyResult").innerHTML = "";
    setLuckyButtons(false);
    if (!dlg.open) dlg.showModal();
  }

  // Öffnen: Deckel springt auf, die Kiste verblasst, der Streifen übernimmt und dreht sich
  function openLuckyBox() {
    const box = document.getElementById("luckyBox");
    const dlg = document.getElementById("luckyDialog");
    if (box.classList.contains("opening") || luckySpinning || !dlg.open) return;
    box.classList.add("opening");
    sound("open");
    setTimeout(() => {
      if (!dlg.open) return;
      const stage = document.getElementById("luckyBoxStage");
      stage.classList.add("leaving");
      setTimeout(() => {
        if (!dlg.open) return;
        stage.classList.add("hidden");
        const win = document.getElementById("luckyWindow");
        win.classList.remove("hidden");
        win.classList.add("fade-in");
        spin();
      }, 380);
    }, 950);
  }

  let luckyCategory = null; // null = Überraschungskiste (alle)
  function luckyPool() {
    return state.products.filter((p) => !(p.options?.groups || []).some((g) => g.required)
      && (luckyCategory === null || p.category === luckyCategory));
  }

  // Auswahl: eine Kiste pro Kategorie plus Überraschungskiste
  function boxTheme(name) {
    const palette = ["#e8323b","#22c55e","#3b82f6","#a855f7","#f59e0b","#ec4899","#14b8a6","#f97316","#6366f1","#84cc16"];
    let h = 0; for (const ch of name) h = (h * 31 + ch.charCodeAt(0)) >>> 0;
    return palette[h % palette.length];
  }
  function renderLuckyPick() {
    const cats = [...new Set(state.products.filter((p) => p.category).map((p) => p.category))];
    const items = [["Überraschung", null, "🎁"], ...cats.map((c) => [c, c, "📦"])];
    document.getElementById("luckyPick").innerHTML = items.map(([label, val]) =>
      `<button type="button" class="lk-pick-btn" data-cat="${esc(val ?? "")}" style="--bc:${val ? boxTheme(val) : "#ffd166"}"><span class="lk-pick-ico">${val ? "📦" : "🎁"}</span><b>${esc(label)}</b></button>`
    ).join("");
  }
  function chooseLuckyBox(val) {
    luckyCategory = val;
    const color = val ? boxTheme(val) : "#e8323b";
    document.documentElement.style.setProperty("--box", color);
    document.getElementById("luckyBoxHint").textContent = val ? `Kiste „${val}“ anklicken zum Öffnen` : "Überraschungskiste anklicken zum Öffnen";
    document.getElementById("luckyPick").classList.add("hidden");
    document.getElementById("luckyBoxStage").classList.remove("hidden");
    document.getElementById("luckyBox").style.setProperty("--box", color);
  }

  function tileHtml(p) {
    const r = RARITY[rarityOf(p.price)];
    const img = p.imageUrl ? `<img src="${esc(p.imageUrl)}" alt="">` : "🥗";
    return `<div class="lk-tile" style="--rc:${r.color}"><div class="lk-img">${img}</div><div class="lk-name">${esc(p.name)}</div><div class="lk-price">${money.format(p.price)}</div></div>`;
  }

  function buildStrip(winner) {
    const pool = luckyPool();
    const strip = document.getElementById("luckyStrip");
    const tiles = [];
    for (let i = 0; i < STRIP_LEN; i++) {
      tiles.push(i === WIN_INDEX ? winner : pool[Math.floor(Math.random() * pool.length)]);
    }
    strip.innerHTML = tiles.map(tileHtml).join("");
    strip.style.transform = "translateX(0px)";
  }

  function setLuckyButtons(enabled) {
    document.getElementById("luckyAgain").disabled = !enabled;
    document.getElementById("luckyAdd").disabled = !enabled;
  }

  function spin() {
    if (luckySpinning) return;
    const pool = luckyPool();
    if (!pool.length) { toast("Keine Produkte ohne Pflichtauswahl verfügbar", true); return; }
    luckyPicked = pool[Math.floor(Math.random() * pool.length)];
    const strip = document.getElementById("luckyStrip");
    const half = strip.parentElement.clientWidth / 2;
    buildStrip(luckyPicked);
    // Abstand und Mitte aus dem echten Layout messen, nicht fest annehmen
    const tileEls = strip.children;
    const pitch = tileEls.length > 1 ? tileEls[1].offsetLeft - tileEls[0].offsetLeft : 160;
    const center = (tileEls[WIN_INDEX]?.offsetWidth || 150) / 2;
    document.getElementById("luckyResult").innerHTML = "";
    setLuckyButtons(false);
    const jitter = Math.round((Math.random() - 0.5) * 60);
    const target = half - (WIN_INDEX * pitch + center) + jitter;
    const t0 = performance.now();
    luckySpinning = true;
    luckyLastIdx = -1;
    let done = false;
    const complete = () => {
      if (done) return;
      done = true;
      cancelAnimationFrame(luckyRaf);
      clearTimeout(luckyGuard);
      strip.style.transform = `translateX(${target}px)`;
      luckySpinning = false;
      finishSpin();
    };
    const step = (now) => {
      if (done) return;
      const t = Math.min(1, (now - t0) / SPIN_MS);
      const pos = target * (1 - Math.pow(1 - t, 4));
      strip.style.transform = `translateX(${pos}px)`;
      const idx = Math.floor((half - pos) / pitch);
      if (idx !== luckyLastIdx) { luckyLastIdx = idx; sound("tick"); }
      if (t < 1) luckyRaf = requestAnimationFrame(step);
      else complete();
    };
    // Sicherheitsnetz: Falls der Browser keine Frames liefert, endet der Lauf trotzdem und die Buttons werden frei
    luckyGuard = setTimeout(complete, SPIN_MS + 900);
    luckyRaf = requestAnimationFrame(step);
  }

  function finishSpin() {
    const r = RARITY[rarityOf(luckyPicked.price)];
    document.getElementById("luckyStrip").children[WIN_INDEX]?.classList.add("win");
    document.getElementById("luckyResult").innerHTML =
      `<div class="lk-won" style="--rc:${r.color}"><span class="lk-rarity">${r.name}</span><b>${esc(luckyPicked.name)}</b><span class="muted small">${money.format(luckyPicked.price)} · ${esc(luckyPicked.unit)}</span></div>`;
    sound("win");
    setLuckyButtons(true);
  }

  function luckyAdd() {
    if (!luckyPicked) return;
    const existing = state.cart.find((c) => c.productId === luckyPicked.id && !Object.keys(c.selections).length);
    if (existing) existing.quantity = Math.min(20, existing.quantity + 1);
    else state.cart.push({ productId: luckyPicked.id, quantity: 1, selections: {} });
    saveCart();
    renderCart();
    toast(`Glück gehabt: ${luckyPicked.name} im Warenkorb`);
    document.getElementById("luckyDialog").close();
  }

  function bindLucky() {
    const dlg = document.getElementById("luckyDialog");
    const muteBtn = document.getElementById("luckyMute");
    const paintMute = () => {
      muteBtn.textContent = luckyMuted ? "🔇" : "🔊";
      muteBtn.setAttribute("aria-label", luckyMuted ? "Ton an" : "Ton aus");
    };
    paintMute();
    document.getElementById("luckyBtn").addEventListener("click", showLuckyBox);
    document.getElementById("luckyPick").addEventListener("click", (e) => {
      const b = e.target.closest("button[data-cat]");
      if (!b) return;
      chooseLuckyBox(b.dataset.cat || null);
    });
    document.getElementById("luckyBack").addEventListener("click", () => showLuckyBox());
    document.getElementById("luckyBox").addEventListener("click", openLuckyBox);
    document.getElementById("luckyAgain").addEventListener("click", showLuckyBox);
    document.getElementById("luckyAdd").addEventListener("click", luckyAdd);
    document.getElementById("luckyClose").addEventListener("click", () => dlg.close());
    muteBtn.addEventListener("click", () => {
      luckyMuted = !luckyMuted;
      localStorage.setItem("lr_mute", luckyMuted ? "1" : "0");
      paintMute();
    });
    dlg.addEventListener("close", () => { cancelAnimationFrame(luckyRaf); clearTimeout(luckyGuard); luckySpinning = false; });
  }

  async function init() {
    bind();
    renderCart();
    try {
      await loadStatic();
      await loadIdentity();
      await refresh();
      setInterval(refresh, 10000);
    } catch (err) {
      toast(err.message, true);
    }
  }

  init();
})();
