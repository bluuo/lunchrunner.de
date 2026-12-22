package de.lunchrunner.backend.service;

import de.lunchrunner.backend.config.AppProperties;
import de.lunchrunner.backend.domain.OtherEntities.SettingEntity;
import de.lunchrunner.backend.model.OrderWindow;
import de.lunchrunner.backend.repo.*;
import de.lunchrunner.backend.web.ApiException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingsService {

    private static final Set<String> ALLOWED = Set.of(
            "order_days", "order_cutoff", "order_mode", "intro_text", "payment_text",
            "price_note", "shop_name", "shop_address", "contact_name", "contact_email");

    private final SettingRepository settings;
    private final ZoneId zone;

    public SettingsService(SettingRepository settings, AppProperties props) {
        this.settings = settings;
        this.zone = ZoneId.of(props.timezone());
    }

    public Map<String, String> all() {
        Map<String, String> result = new LinkedHashMap<>();
        for (SettingEntity s : settings.findAll()) {
            result.put(s.getKey(), s.getValue());
        }
        return result;
    }

    public String get(String key) {
        return settings.findById(key).map(SettingEntity::getValue).orElse("");
    }

    public OrderWindow.State windowState(ZonedDateTime now) {
        String mode = get("order_mode");
        if (mode.isBlank()) {
            mode = OrderWindow.AUTO;
        }
        return OrderWindow.evaluate(now, mode, OrderWindow.parseDays(get("order_days")), OrderWindow.parseCutoff(get("order_cutoff")));
    }

    public OrderWindow.State windowState() {
        return windowState(ZonedDateTime.now(zone));
    }

    @Transactional
    public Map<String, String> update(Map<String, String> values) {
        for (Map.Entry<String, String> entry : values.entrySet()) {
            String key = entry.getKey();
            if (!ALLOWED.contains(key)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Unbekannte Einstellung: " + key);
            }
            String value = entry.getValue() == null ? "" : entry.getValue().trim();
            if (value.length() > 2000) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Text zu lang: " + key);
            }
            validate(key, value);
            settings.save(new SettingEntity(key, value));
        }
        return all();
    }

    private void validate(String key, String value) {
        try {
            switch (key) {
                case "order_days" -> OrderWindow.parseDays(value);
                case "order_cutoff" -> OrderWindow.parseCutoff(value);
                case "order_mode" -> {
                    if (!Set.of(OrderWindow.AUTO, OrderWindow.OPEN, OrderWindow.CLOSED).contains(value)) {
                        throw new IllegalArgumentException("Bestellmodus muss auto, open oder closed sein.");
                    }
                }
                case "contact_email" -> {
                    if (!value.isEmpty() && !value.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
                        throw new IllegalArgumentException("Ungültige E-Mail-Adresse.");
                    }
                }
                default -> { }
            }
        } catch (java.time.format.DateTimeParseException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Uhrzeit im Format HH:mm angeben (z. B. 11:30).");
        }
    }
}
