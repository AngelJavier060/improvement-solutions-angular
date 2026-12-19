package com.improvementsolutions.repository;

import com.improvementsolutions.model.EmployeeResumeItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EmployeeResumeItemRepository extends JpaRepository<EmployeeResumeItem, Long> {
    List<EmployeeResumeItem> findByBusinessEmployeeIdOrderByIdDesc(Long businessEmployeeId);
}
