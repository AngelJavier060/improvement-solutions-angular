package com.improvementsolutions.dto;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Data
public class OccupationalExamDto {
    private Long id;
    private Long businessEmployeeId;
    private String employeeName;
    private String cedula;
    private String positionName;
    private String departmentName;
    private String imagePath;
    private String examType;
    private String title;
    private String detail;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate issueDate;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate expiryDate;
    private String fileName;
    private String filePath;
    private Boolean hasFile;
}
