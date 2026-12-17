package com.improvementsolutions.dto.birthday;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class BirthdayUpcomingDto {
    private boolean enabled;
    private boolean mailConfigured;
    private String companyName;
    private String companyEmail;
    private boolean companyHasEmail;
    private List<String> noticeEmails = new ArrayList<>();
    private boolean anniversaryEnabled;
    private String message;
    private List<BirthdayUpcomingItemDto> items = new ArrayList<>();
    private List<BirthdayUpcomingItemDto> anniversaries = new ArrayList<>();
    private String info;
    private String anniversaryInfo;
}
