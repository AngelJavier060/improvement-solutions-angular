package com.improvementsolutions.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class EmployeeResumeDto {
    private String profile = "";
    private List<EmployeeResumeItemDto> experience = new ArrayList<>();
    private List<EmployeeResumeItemDto> education = new ArrayList<>();
    private List<EmployeeResumeItemDto> skills = new ArrayList<>();
    private List<EmployeeResumeItemDto> references = new ArrayList<>();
}
