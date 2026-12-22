package de.lunchrunner.backend.service;

import de.lunchrunner.backend.config.AppProperties;
import de.lunchrunner.backend.web.ApiException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/** Produktbilder: nur JPG/PNG/WebP, Typ per Magic-Bytes geprüft, Dateiname = UUID. */
@Service
public class UploadService {

    private final Path dir;

    public UploadService(AppProperties props) {
        this.dir = Path.of(props.uploadDir()).toAbsolutePath().normalize();
    }

    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Keine Datei ausgewählt.");
        }
        if (file.getSize() > 2 * 1024 * 1024) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "Datei ist größer als 2 MB.");
        }
        String ext;
        try (InputStream in = file.getInputStream()) {
            byte[] head = in.readNBytes(12);
            ext = detect(head);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Datei konnte nicht gelesen werden.");
        }
        if (ext == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Nur JPG, PNG oder WebP sind erlaubt.");
        }
        String name = UUID.randomUUID() + "." + ext;
        try {
            Files.createDirectories(dir);
            file.transferTo(dir.resolve(name));
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Bild konnte nicht gespeichert werden.");
        }
        return "/uploads/" + name;
    }

    /** Löscht nur Dateien aus dem Upload-Ordner, nie beliebige Pfade. */
    public void deleteIfUpload(String url) {
        if (url == null || !url.startsWith("/uploads/")) {
            return;
        }
        String name = url.substring("/uploads/".length());
        if (name.contains("/") || name.contains("..")) {
            return;
        }
        try {
            Files.deleteIfExists(dir.resolve(name));
        } catch (IOException ignored) {
            // Altes Bild bleibt liegen, kein Fehler für den Nutzer
        }
    }

    static String detect(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "png";
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "webp";
        }
        return null;
    }
}
