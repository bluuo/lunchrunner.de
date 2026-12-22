package de.lunchrunner.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.lunchrunner.backend.config.AppProperties;
import de.lunchrunner.backend.domain.OtherEntities.DeviceEntity;
import de.lunchrunner.backend.repo.*;
import de.lunchrunner.backend.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Erkennt Besteller ohne Konto: Gerät (UUID im Browser) plus Netzwerk-/Browser-Fingerabdruck
 * (gesalzener Hash von IP und User-Agent). IPs werden nie im Klartext gespeichert.
 */
@Service
public class IdentityService {

    public record Identity(boolean known, String name, String suggestion) {}

    private final DeviceRepository devices;
    private final AppProperties props;

    public IdentityService(DeviceRepository devices, AppProperties props) {
        this.devices = devices;
        this.props = props;
    }

    public static String hash(String salt, String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((salt + "|" + (value == null ? "" : value)).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Transactional
    public Identity resolve(UUID deviceId, String ip, String userAgent) {
        String ipHash = hash(props.ipSalt(), ip);
        String uaHash = hash(props.ipSalt(), userAgent);
        OffsetDateTime now = OffsetDateTime.now();
        DeviceEntity device = devices.findById(deviceId).orElse(null);
        if (device == null) {
            device = new DeviceEntity(deviceId, ipHash, uaHash, now);
        } else {
            device.setIpHash(ipHash);
            device.setUaHash(uaHash);
            device.setLastSeen(now);
        }
        devices.save(device);
        if (device.getDisplayName() != null) {
            return new Identity(true, device.getDisplayName(), null);
        }
        String suggestion = devices
                .findFirstByIpHashAndUaHashAndDisplayNameIsNotNullOrderByLastSeenDesc(ipHash, uaHash)
                .map(DeviceEntity::getDisplayName)
                .orElse(null);
        return new Identity(false, null, suggestion);
    }

    @Transactional
    public Identity setName(UUID deviceId, String rawName, String ip, String userAgent) {
        String name = validateName(rawName);
        resolve(deviceId, ip, userAgent);
        DeviceEntity device = devices.findById(deviceId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Gerät unbekannt."));
        device.setDisplayName(name);
        devices.save(device);
        return new Identity(true, name, null);
    }

    public String nameFor(UUID deviceId) {
        return devices.findById(deviceId).map(DeviceEntity::getDisplayName).orElse(null);
    }

    static String validateName(String raw) {
        if (raw == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Bitte einen Namen angeben.");
        }
        String name = raw.trim().replaceAll("\\s+", " ");
        if (name.length() < 2 || name.length() > 40) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Der Name muss 2 bis 40 Zeichen lang sein.");
        }
        if (name.chars().anyMatch(Character::isISOControl)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Der Name enthält ungültige Zeichen.");
        }
        return name;
    }
}
