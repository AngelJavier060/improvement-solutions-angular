package com.improvementsolutions.repository;

import com.improvementsolutions.model.EppSection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EppSectionRepository extends JpaRepository<EppSection, Long> {

    List<EppSection> findAllByOrderByNameAsc();

    @Query("SELECT s FROM EppSection s LEFT JOIN FETCH s.family ORDER BY s.name")
    List<EppSection> findAllWithFamily();

    @Query("SELECT s FROM EppSection s LEFT JOIN FETCH s.family WHERE s.id = :id")
    Optional<EppSection> findByIdWithFamily(@Param("id") Long id);

    @Query("SELECT CASE WHEN COUNT(s) > 0 THEN true ELSE false END FROM EppSection s " +
           "WHERE s.family.id = :familyId AND LOWER(TRIM(s.name)) = LOWER(TRIM(:name)) " +
           "AND (:id IS NULL OR s.id <> :id)")
    boolean existsByFamilyAndName(@Param("familyId") Long familyId, @Param("name") String name, @Param("id") Long id);

    @Query("SELECT CASE WHEN COUNT(s) > 0 THEN true ELSE false END FROM EppSection s " +
           "WHERE s.family.id = :familyId AND UPPER(TRIM(s.code)) = UPPER(TRIM(:code)) " +
           "AND (:id IS NULL OR s.id <> :id)")
    boolean existsByFamilyAndCode(@Param("familyId") Long familyId, @Param("code") String code, @Param("id") Long id);
}
