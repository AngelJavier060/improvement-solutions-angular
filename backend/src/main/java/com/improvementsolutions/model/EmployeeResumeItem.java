package com.improvementsolutions.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "employee_resume_items")
@Data
@NoArgsConstructor
public class EmployeeResumeItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "business_employee_id", nullable = false)
    private BusinessEmployee businessEmployee;

    /** EXPERIENCE, EDUCATION, SKILL o REFERENCE */
    @Column(nullable = false, length = 20)
    private String section;

    @Column(length = 180)
    private String title;

    @Column(length = 180)
    private String subtitle;

    @Column(length = 40)
    private String kind;

    @Column(name = "period_from", length = 7)
    private String periodFrom;

    @Column(name = "period_to", length = 7)
    private String periodTo;

    @Column(name = "year_value", length = 4)
    private String yearValue;

    @Column(length = 40)
    private String phone;

    @Column(length = 900)
    private String description;

    @Column(name = "file_path", length = 512)
    private String filePath;

    @Column(name = "file_name", length = 255)
    private String fileName;
}
