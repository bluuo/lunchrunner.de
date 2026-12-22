package de.lunchrunner.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.lunchrunner.backend.web.ApiException;
import org.junit.jupiter.api.Test;

class IdentityAndUploadTest {

    @Test
    void fingerprintIstStabilUndGesalzen() {
        String a = IdentityService.hash("salz", "192.168.1.10");
        assertThat(a).isEqualTo(IdentityService.hash("salz", "192.168.1.10"));
        assertThat(a).isNotEqualTo(IdentityService.hash("anderes-salz", "192.168.1.10"));
        assertThat(a).doesNotContain("192.168");
        assertThat(a).hasSize(64);
    }

    @Test
    void namenWerdenGeprueft() {
        assertThat(IdentityService.validateName("  Michael   B.  ")).isEqualTo("Michael B.");
        assertThatThrownBy(() -> IdentityService.validateName("A")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> IdentityService.validateName("x".repeat(41))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> IdentityService.validateName(null)).isInstanceOf(ApiException.class);
    }

    @Test
    void erkenntBildtypenPerMagicBytes() {
        assertThat(UploadService.detect(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0, 0, 0, 0, 0, 0, 0, 0})).isEqualTo("jpg");
        assertThat(UploadService.detect(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0, 0, 0, 0})).isEqualTo("png");
        assertThat(UploadService.detect("RIFF0000WEBPVP8 ".getBytes())).isEqualTo("webp");
        assertThat(UploadService.detect("<html>nope</html>".getBytes())).isNull();
    }
}
