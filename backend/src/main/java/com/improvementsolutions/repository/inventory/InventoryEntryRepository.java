package com.improvementsolutions.repository.inventory;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.improvementsolutions.model.inventory.InventoryEntry;
import com.improvementsolutions.model.inventory.enums.EntryStatus;

@Repository
public interface InventoryEntryRepository extends JpaRepository<InventoryEntry, Long> {
    
    // Buscar entradas por empresa
    List<InventoryEntry> findByBusinessIdOrderByEntryDateDesc(Long businessId);
    
    // Buscar por empresa y rango de fechas
    @Query("SELECT e FROM InventoryEntry e WHERE e.business.id = ?1 AND e.entryDate BETWEEN ?2 AND ?3 ORDER BY e.entryDate DESC")
    List<InventoryEntry> findByBusinessAndDateRange(Long businessId, LocalDate startDate, LocalDate endDate);
    
    // Buscar por empresa y proveedor
    List<InventoryEntry> findByBusinessIdAndSupplierIdOrderByEntryDateDesc(Long businessId, Long supplierId);
    
    // Buscar por empresa y estado
    List<InventoryEntry> findByBusinessIdAndStatusOrderByEntryDateDesc(Long businessId, EntryStatus status);
    
    // Verificar si existe un número de entrada para una empresa
    boolean existsByBusinessIdAndEntryNumber(Long businessId, String entryNumber);

    /** Números de entrada de la empresa que empiezan con un prefijo (ej. ENT-2026-). */
    @Query("SELECT e.entryNumber FROM InventoryEntry e WHERE e.business.id = ?1 AND e.entryNumber LIKE CONCAT(?2, '%')")
    List<String> findEntryNumbersByBusinessIdAndPrefix(Long businessId, String prefix);

    /** Proveedor de la última entrada confirmada de esa variante. */
    @Query(value = """
        SELECT COALESCE(s.name, NULLIF(e.origin, ''))
        FROM inventory_entry_details d
        JOIN inventory_entries e ON e.id = d.entry_id
        LEFT JOIN inventory_suppliers s ON s.id = e.supplier_id
        WHERE d.variant_id = :variantId
          AND e.status = 'CONFIRMADO'
          AND (s.name IS NOT NULL OR (e.origin IS NOT NULL AND e.origin <> ''))
        ORDER BY e.entry_date DESC, e.id DESC
        LIMIT 1
        """, nativeQuery = true)
    String findLatestSupplierName(@Param("variantId") Long variantId);
}
