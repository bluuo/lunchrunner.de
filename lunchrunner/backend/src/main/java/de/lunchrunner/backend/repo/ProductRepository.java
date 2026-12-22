package de.lunchrunner.backend.repo;

import de.lunchrunner.backend.domain.ProductEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<ProductEntity, UUID> {
    List<ProductEntity> findByActiveTrueOrderBySortOrderAscNameAsc();
    List<ProductEntity> findAllByOrderBySortOrderAscNameAsc();
}
