package de.lunchrunner.backend.repo;

import de.lunchrunner.backend.domain.OtherEntities.FeedbackEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeedbackRepository extends JpaRepository<FeedbackEntity, UUID> {
    List<FeedbackEntity> findAllByOrderByCreatedAtDesc();
}
