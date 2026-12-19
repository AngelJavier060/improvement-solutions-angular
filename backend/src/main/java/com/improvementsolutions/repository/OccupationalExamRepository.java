package com.improvementsolutions.repository;

import com.improvementsolutions.model.OccupationalExam;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OccupationalExamRepository extends JpaRepository<OccupationalExam, Long> {

    @Query("""
            select e from OccupationalExam e
            join fetch e.businessEmployee be
            join fetch be.business b
            left join fetch be.positionEntity
            left join fetch be.department
            left join fetch be.contractorBlock
            left join fetch be.contractorCompany
            where b.ruc = :ruc
            order by e.expiryDate asc, e.id desc
            """)
    List<OccupationalExam> findByBusinessRuc(@Param("ruc") String ruc);
}
