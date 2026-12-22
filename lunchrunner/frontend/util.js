// Gemeinsame Helfer für alle Seiten: API, Geld, Toasts, Escaping, Gerät-ID.
const LR = (() => {
  const money = new Intl.NumberFormat("de-DE", { style: "currency", currency: "EUR" });

  function esc(value) {
    return String(value ?? "").replace(/[&<>"']/g, (c) => ({
      "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;",
    }[c]));
  }

  function deviceId() {
    let id = localStorage.getItem("lr_device");
    if (!id) {
      id = crypto.randomUUID();
      localStorage.setItem("lr_device", id);
    }
    return id;
  }

  async function api(path, { method = "GET", body, token } = {}) {
    const headers = { "X-Device-Id": deviceId() };
    if (body !== undefined) headers["Content-Type"] = "application/json";
    if (token) headers.Authorization = `Bearer ${token}`;
    const res = await fetch(`/api${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
    const text = await res.text();
    let data = null;
    try { data = text ? JSON.parse(text) : null; } catch { data = null; }
    if (!res.ok) {
      const err = new Error((data && data.error) || `Fehler ${res.status}`);
      err.status = res.status;
      throw err;
    }
    return data;
  }

  function toast(message, isError = false) {
    let wrap = document.querySelector(".toast-wrap");
    if (!wrap) {
      wrap = document.createElement("div");
      wrap.className = "toast-wrap";
      document.body.appendChild(wrap);
    }
    const el = document.createElement("div");
    el.className = `toast${isError ? " error" : ""}`;
    el.textContent = message;
    wrap.appendChild(el);
    setTimeout(() => el.remove(), 3200);
  }

  /** Optionen eines Produkts in eine lesbare Zeile wandeln, z. B. "Knoblauch, Käse". */
  function optionsText(selections) {
    return (selections || []).map((s) => s.valueLabel).join(", ");
  }

  /** Preis einer Position wie der Server ihn berechnet (Vorschau, Server bleibt maßgeblich). */
  function priceOf(product, selections, quantity) {
    let unit = Number(product.price);
    for (const group of product.options?.groups || []) {
      for (const label of selections[group.id] || []) {
        const v = group.values.find((x) => x.label === label);
        if (v) unit += Number(v.priceDelta);
      }
    }
    unit = Math.round(unit * 100) / 100;
    return { unit, line: Math.round(unit * quantity * 100) / 100 };
  }

  function todayBerlin() {
    return new Intl.DateTimeFormat("en-CA", { timeZone: "Europe/Berlin" }).format(new Date());
  }

  return { money, esc, api, toast, deviceId, optionsText, priceOf, todayBerlin };
})();
