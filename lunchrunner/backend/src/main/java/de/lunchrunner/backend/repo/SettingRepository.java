package de.lunchrunner.backend.repo;

import de.lunchrunner.backend.domain.OtherEntities.SettingEntity;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SettingRepository extends JpaRepository<SettingEntity, String> {

}
