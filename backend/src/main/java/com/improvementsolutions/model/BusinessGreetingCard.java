package com.improvementsolutions.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "business_greeting_cards",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_greeting_card",
                columnNames = {"business_id", "kind", "slot"}
        )
)
@Getter
@Setter
@NoArgsConstructor
public class BusinessGreetingCard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "business_id", nullable = false)
    private Long businessId;

    /** birthday o anniversary. */
    @Column(nullable = false, length = 20)
    private String kind;

    @Column(nullable = false)
    private Integer slot;

    @Column(name = "file_path", length = 500)
    private String filePath;

    @Column(columnDefinition = "TEXT")
    private String placement;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
