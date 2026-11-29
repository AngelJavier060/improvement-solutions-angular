package com.improvementsolutions.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "obligation_matrices")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ObligationMatrix {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "legal_compliance", nullable = false, columnDefinition = "TEXT")
    private String legalCompliance;

    @Column(name = "legal_regulation", nullable = false, columnDefinition = "TEXT")
    private String legalRegulation;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    /** Nombre visible. En registros antiguos coincide con el cumplimiento legal. */
    @Column(name = "name", columnDefinition = "TEXT")
    private String name;

    @Column(name = "department_id", nullable = false)
    private Long departmentId;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    public String getName() {
        if (this.name != null && !this.name.isBlank()) {
            return this.name;
        }
        return this.legalCompliance;
    }

    public void setName(String name) {
        this.name = name == null ? null : name.trim();
    }

    @PrePersist
    @PreUpdate
    void completeRequiredFields() {
        if (legalCompliance != null) {
            legalCompliance = legalCompliance.trim();
        }
        if (legalRegulation != null) {
            legalRegulation = legalRegulation.trim();
        }
        if (description != null) {
            description = description.trim();
        }
        if (name == null || name.isBlank()) {
            name = legalCompliance;
        }
        if ((legalCompliance == null || legalCompliance.isBlank()) && name != null && !name.isBlank()) {
            legalCompliance = name;
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        updatedAt = LocalDateTime.now();
    }
}
