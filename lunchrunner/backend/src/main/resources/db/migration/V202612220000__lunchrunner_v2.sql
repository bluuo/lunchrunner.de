-- Lunchrunner v2: Bilder, Einheiten, Sortierung, Bestelltag, Gerätekennung, Einstellungen, Rückmeldungen

ALTER TABLE products ADD COLUMN IF NOT EXISTS image_path TEXT;
ALTER TABLE products ADD COLUMN IF NOT EXISTS unit TEXT NOT NULL DEFAULT 'Stück';
ALTER TABLE products ADD COLUMN IF NOT EXISTS sort_order INT NOT NULL DEFAULT 0;

ALTER TABLE orders ADD COLUMN IF NOT EXISTS order_date DATE NOT NULL DEFAULT CURRENT_DATE;
CREATE INDEX IF NOT EXISTS idx_orders_order_date ON orders(order_date);

CREATE TABLE IF NOT EXISTS known_devices (
    device_id UUID PRIMARY KEY,
    display_name TEXT,
    ip_hash TEXT NOT NULL,
    ua_hash TEXT NOT NULL,
    first_seen TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_seen TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_devices_fingerprint ON known_devices(ip_hash, ua_hash);

CREATE TABLE IF NOT EXISTS app_settings (
    setting_key TEXT PRIMARY KEY,
    setting_value TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS feedback (
    id UUID PRIMARY KEY,
    feedback_type TEXT NOT NULL,
    author_name TEXT,
    message TEXT NOT NULL,
    handled BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO app_settings (setting_key, setting_value) VALUES
    ('order_days', 'TUE,WED'),
    ('order_cutoff', '11:30'),
    ('order_mode', 'auto'),
    ('intro_text', 'Lieferservice über REWE: Essen holen lassen statt Pause verplempern.'),
    ('payment_text', 'Bezahlung: PayPal oder passend in bar.'),
    ('price_note', 'Maßgeblich für die Abrechnung sind die Preise zum Zeitpunkt der Bestellung, wie sie auf der Rechnung ausgewiesen werden. Bei Preisabweichungen bitte über das Formular melden, nur für den jeweiligen Bestelltag prüfbar.'),
    ('rewe_name', 'REWE Lieferservice'),
    ('rewe_address', 'Adresse im Admin hinterlegen'),
    ('contact_name', ''),
    ('contact_email', 'michael.barborka@outlook.com')
ON CONFLICT (setting_key) DO NOTHING;
