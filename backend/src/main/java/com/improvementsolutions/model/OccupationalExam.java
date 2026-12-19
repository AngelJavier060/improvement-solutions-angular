package com.improvementsolutions.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@Table(name = "occupational_exams")
@Data
@NoArgsConstructor
public class OccupationalExam {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "business_employee_id", nullable = false)
    private BusinessEmployee businessEmployee;

    /** PERIODICO, PREOCUPACIONAL, ALTURA o REINTEGRO */
    @Column(name = "exam_type", nullable = false, length = 30)
    private String examType;

    @Column(nullable = false, length = 180)
    private String title;

    @Column(length = 240)
    private String detail;

    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "file_path", length = 512)
    private String filePath;

    @Column(name = "file_name", length = 255)
    private String fileName;
}
