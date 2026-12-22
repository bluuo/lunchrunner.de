package de.lunchrunner.backend.repo;

import de.lunchrunner.backend.domain.OrderEntity;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<OrderEntity, UUID> {
    List<OrderEntity> findByOrderDateOrderByCustomerNameAsc(LocalDate orderDate);
    List<OrderEntity> findByOrderDateGreaterThanEqual(LocalDate from);
    Optional<OrderEntity> findFirstByDeviceIdAndOrderDate(UUID deviceId, LocalDate orderDate);
}
