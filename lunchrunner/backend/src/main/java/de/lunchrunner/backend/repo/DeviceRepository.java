package de.lunchrunner.backend.repo;

import de.lunchrunner.backend.domain.OtherEntities.DeviceEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceRepository extends JpaRepository<DeviceEntity, UUID> {
    Optional<DeviceEntity> findFirstByIpHashAndUaHashAndDisplayNameIsNotNullOrderByLastSeenDesc(String ipHash, String uaHash);
}
