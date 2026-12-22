package de.lunchrunner.backend.service;

import de.lunchrunner.backend.domain.OtherEntities.FeedbackEntity;
import de.lunchrunner.backend.repo.*;
import de.lunchrunner.backend.web.ApiException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Rückmeldungen: fehlende Produkte und Preisabweichungen. */
@Service
public class FeedbackService {

    public static final String PRODUCT_REQUEST = "PRODUCT_REQUEST";
    public static final String PRICE_DEVIATION = "PRICE_DEVIATION";

    public record FeedbackDto(UUID id, String type, String authorName, String message, boolean handled, String createdAt) {}

    private final FeedbackRepository feedback;
    private final IdentityService identity;

    public FeedbackService(FeedbackRepository feedback, IdentityService identity) {
        this.feedback = feedback;
        this.identity = identity;
    }

    @Transactional
    public FeedbackDto create(UUID deviceId, String type, String message) {
        if (!PRODUCT_REQUEST.equals(type) && !PRICE_DEVIATION.equals(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unbekannte Art der Rückmeldung.");
        }
        String text = message == null ? "" : message.trim();
        if (text.length() < 5 || text.length() > 2000) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Bitte 5 bis 2000 Zeichen eingeben.");
        }
        String author = deviceId == null ? null : identity.nameFor(deviceId);
        FeedbackEntity saved = feedback.save(new FeedbackEntity(UUID.randomUUID(), type, author, text));
        return toDto(saved);
    }

    public List<FeedbackDto> list() {
        return feedback.findAllByOrderByCreatedAtDesc().stream().map(this::toDto).toList();
    }

    @Transactional
    public FeedbackDto setHandled(UUID id, boolean handled) {
        FeedbackEntity entity = feedback.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rückmeldung nicht gefunden."));
        entity.setHandled(handled);
        return toDto(feedback.save(entity));
    }

    private FeedbackDto toDto(FeedbackEntity f) {
        return new FeedbackDto(f.getId(), f.getType(), f.getAuthorName(), f.getMessage(), f.isHandled(),
                f.getCreatedAt() == null ? null : f.getCreatedAt().toString());
    }
}
