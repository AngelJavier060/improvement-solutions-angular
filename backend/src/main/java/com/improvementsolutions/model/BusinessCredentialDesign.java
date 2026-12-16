package com.improvementsolutions.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "business_credential_designs",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_business_credential_design_slot",
                columnNames = {"business_id", "slot"}
        )
)
@Getter
@Setter
@NoArgsConstructor
public class BusinessCredentialDesign {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "business_id", nullable = false)
    private Long businessId;

    @Column(nullable = false)
    private Integer slot;

    @Column(name = "file_path", length = 500)
    private String filePath;

    /** CORPORATIVA, BANDA u OSCURA: dónde se colocan foto, nombre y cargo. */
    @Column(length = 20)
    private String layout;

    /** Posición de cada campo, en porcentaje del ancho y alto de esta plantilla. */
    @Column(columnDefinition = "TEXT")
    private String placement;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
