package com.improvementsolutions.dto.expiry;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class ExpiryAlertConfigDto {
    private boolean enabled = true;
    private List<String> emails = new ArrayList<>();
    private List<Long> userIds = new ArrayList<>();
    private List<Integer> thresholds = new ArrayList<>(List.of(15, 10, 5, 0));
    /** Cuántas veces al día se envía el mismo aviso (1 a 3). */
    private int notifyTimes = 1;
    /** Horas del día, formato HH:mm. Una por cada vez. */
    private List<String> notifyHours = new ArrayList<>(List.of("08:00"));
    private boolean fleet = true;
    private boolean personnelDocuments = true;
    private boolean personnelCourses = true;
    private boolean personnelCards = true;
    private boolean personnelContracts = true;
}
