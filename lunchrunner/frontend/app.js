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
  function renderProducts() {
    const wrap = document.getElementById("products");
    if (!state.products.length) {
      wrap.innerHTML = '<div class="panel empty">Noch keine Produkte im Sortiment.</div>';
      return;
    }
    wrap.innerHTML = state.products.map(productCard).join("");
    wrap.querySelectorAll("article.card").forEach((card) => {
      card.addEventListener("input", () => updateCardPrice(card));
      card.addEventListener("change", () => updateCardPrice(card));
      card.querySelector(".qty-minus").addEventListener("click", () => changeQty(card, -1));
      card.querySelector(".qty-plus").addEventListener("click", () => changeQty(card, +1));
      card.querySelector(".add-btn").addEventListener("click", () => addToCart(card));
      updateCardPrice(card);
    });
  }

  function productCard(p) {
    const media = p.imageUrl
      ? `<img src="${esc(p.imageUrl)}" alt="${esc(p.name)}" loading="lazy">`
      : "🥗";
    const groups = (p.options?.groups || []).map((g) => {
      const type = g.type === "multi" ? "checkbox" : "radio";
      const inputs = g.values.map((v) => `
        <label class="opt">
          <span><input type="${type}" name="g-${esc(p.id)}-${esc(g.id)}" value="${esc(v.label)}" data-group="${esc(g.id)}">${esc(v.label)}</span>
          <span class="delta">${Number(v.priceDelta) > 0 ? "+" + money.format(v.priceDelta) : ""}</span>
        </label>`).join("");
      return `<fieldset class="opt-group"><legend>${esc(g.label)}${g.required ? '<span class="req">*</span>' : ""}</legend>${inputs}</fieldset>`;
    }).join("");
    return `
      <article class="card" data-id="${esc(p.id)}">
        <div class="media">${media}</div>
        <div class="body">
          <div class="title"><h3>${esc(p.name)}</h3><span class="price">${money.format(p.price)}</span></div>
          <div class="meta">${esc(p.unit)}${p.category ? " · " + esc(p.category) : ""}</div>
          ${p.description ? `<p class="desc">${esc(p.description)}</p>` : ""}
          ${groups}
          <div class="add-row">
            <div class="stepper">
              <button type="button" class="qty-minus" aria-label="weniger">−</button>
              <span class="qty">1</span>
              <button type="button" class="qty-plus" aria-label="mehr">+</button>
            </div>
            <button type="button" class="btn primary add-btn">Hinzufügen · <span class="line-price">${money.format(p.price)}</span></button>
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
    // Gleiche Position (Produkt + Optionen) zusammenführen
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
    document.getElementById("submitBtn").addEventListener("click", submit);
    document.getElementById("deleteBtn").addEventListener("click", removeOrder);
    document.getElementById("clearBtn").addEventListener("click", () => {
      state.cart = [];
      saveCart();
      renderCart();
    });
    document.getElementById("changeNameBtn").addEventListener("click", () => openNameDialog(null));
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
