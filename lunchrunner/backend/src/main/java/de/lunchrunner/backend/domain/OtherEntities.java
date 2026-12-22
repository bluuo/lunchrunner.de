package de.lunchrunner.backend.domain;

// Hinweis: Java erlaubt nur eine öffentliche Top-Level-Klasse pro Datei. Die Entities
// liegen daher in eigenen Dateien; diese Datei enthält nur die kleineren Entities als
// statische Member-Klassen, damit die Imports übersichtlich bleiben.

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;

public final class OtherEntities {

    private OtherEntities() {}

    @Entity
    @Table(name = "known_devices")
    public static class DeviceEntity {
        @Id
        @Column(name = "device_id")
        private UUID deviceId;

        @Column(name = "display_name")
        private String displayName;

        @Column(name = "ip_hash", nullable = false)
        private String ipHash;

        @Column(name = "ua_hash", nullable = false)
        private String uaHash;

        @Column(name = "first_seen", nullable = false, updatable = false)
        private OffsetDateTime firstSeen;

        @Column(name = "last_seen", nullable = false)
        private OffsetDateTime lastSeen;

        protected DeviceEntity() {}

        public DeviceEntity(UUID deviceId, String ipHash, String uaHash, OffsetDateTime now) {
            this.deviceId = deviceId;
            this.ipHash = ipHash;
            this.uaHash = uaHash;
            this.firstSeen = now;
            this.lastSeen = now;
        }

        public UUID getDeviceId() { return deviceId; }
        public String getDisplayName() { return displayName; }
        public void setDisplayName(String displayName) { this.displayName = displayName; }
        public String getIpHash() { return ipHash; }
        public void setIpHash(String ipHash) { this.ipHash = ipHash; }
        public String getUaHash() { return uaHash; }
        public void setUaHash(String uaHash) { this.uaHash = uaHash; }
        public OffsetDateTime getLastSeen() { return lastSeen; }
        public void setLastSeen(OffsetDateTime lastSeen) { this.lastSeen = lastSeen; }
    }

    @Entity
    @Table(name = "app_settings")
    public static class SettingEntity {
        @Id
        @Column(name = "setting_key")
        private String key;

        @Column(name = "setting_value", nullable = false)
        private String value;

        protected SettingEntity() {}

        public SettingEntity(String key, String value) {
            this.key = key;
            this.value = value;
        }

        public String getKey() { return key; }
        public String getValue() { return value; }
        public void setValue(String value) { this.value = value; }
    }

    @Entity
    @Table(name = "feedback")
    public static class FeedbackEntity {
        @Id
        private UUID id;

        @Column(name = "feedback_type", nullable = false)
        private String type;

        @Column(name = "author_name")
        private String authorName;

        @Column(name = "message", nullable = false)
        private String message;

        @Column(name = "handled", nullable = false)
        private boolean handled;

        @Column(name = "created_at", nullable = false, updatable = false, insertable = false)
        private OffsetDateTime createdAt;

        protected FeedbackEntity() {}

        public FeedbackEntity(UUID id, String type, String authorName, String message) {
            this.id = id;
            this.type = type;
            this.authorName = authorName;
            this.message = message;
        }

        public UUID getId() { return id; }
        public String getType() { return type; }
        public String getAuthorName() { return authorName; }
        public String getMessage() { return message; }
        public boolean isHandled() { return handled; }
        public void setHandled(boolean handled) { this.handled = handled; }
        public OffsetDateTime getCreatedAt() { return createdAt; }
    }
}
