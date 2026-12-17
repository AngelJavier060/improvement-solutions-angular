package com.improvementsolutions.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.improvementsolutions.dto.expiry.ExpiryAlertConfigDto;
import com.improvementsolutions.dto.expiry.ExpiryAlertItemDto;
import com.improvementsolutions.dto.expiry.ExpiryAlertPreviewDto;
import com.improvementsolutions.model.*;
import com.improvementsolutions.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ExpiryNotificationService {

    private static final Pattern EMAIL = Pattern.compile("^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$", Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final List<Integer> DEFAULT_THRESHOLDS = List.of(15, 10, 5, 0);
    private static final List<Integer> PREVIOUS_THRESHOLDS = List.of(10, 5, 0);
    private static final List<Integer> WITHOUT_FIVE = List.of(15, 10, 0);
    private static final List<Integer> LEGACY_THRESHOLDS = List.of(30, 15, 7);
    private static final List<String> DEFAULT_HOURS = List.of("08:00", "12:00", "16:00");
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");

    private final BusinessRepository businessRepository;
    private final UserRepository userRepository;
    private final FleetComplianceDocumentRepository fleetComplianceDocumentRepository;
    private final BusinessEmployeeDocumentRepository employeeDocumentRepository;
    private final BusinessEmployeeCourseRepository employeeCourseRepository;
    private final BusinessEmployeeCardRepository employeeCardRepository;
    private final BusinessEmployeeContractRepository employeeContractRepository;
    private final ExpiryAlertSentRepository expiryAlertSentRepository;
    private final EmailService emailService;
    private final ObjectMapper objectMapper;

    public ExpiryAlertConfigDto defaultConfig() {
        return new ExpiryAlertConfigDto();
    }

    public ExpiryAlertConfigDto parseConfig(String json) {
        if (json == null || json.isBlank()) {
            return defaultConfig();
        }
        try {
            ExpiryAlertConfigDto dto = objectMapper.readValue(json, ExpiryAlertConfigDto.class);
            dto.setThresholds(normalizeThresholds(dto.getThresholds()));
            applySchedule(dto);
            if (dto.getEmails() == null) dto.setEmails(new ArrayList<>());
            if (dto.getUserIds() == null) dto.setUserIds(new ArrayList<>());
            return dto;
        } catch (Exception e) {
            log.warn("No se pudo leer expiry_notification_config: {}", e.getMessage());
            return defaultConfig();
        }
    }

    public String toJson(ExpiryAlertConfigDto dto) {
        try {
            ExpiryAlertConfigDto clean = dto == null ? defaultConfig() : dto;
            clean.setEmails(normalizeEmails(clean.getEmails()));
            if (clean.getUserIds() == null) clean.setUserIds(new ArrayList<>());
            clean.setThresholds(normalizeThresholds(clean.getThresholds()));
            applySchedule(clean);
            return objectMapper.writeValueAsString(clean);
        } catch (Exception e) {
            throw new IllegalArgumentException("Configuración de avisos inválida");
        }
    }

    @Transactional(readOnly = true)
    public ExpiryAlertConfigDto getConfig(Long businessId) {
        Business business = requireBusiness(businessId);
        return parseConfig(business.getExpiryNotificationConfig());
    }

    @Transactional
    public ExpiryAlertConfigDto saveConfig(Long businessId, ExpiryAlertConfigDto dto) {
        Business business = requireBusiness(businessId);
        String json = toJson(dto);
        business.setExpiryNotificationConfig(json);
        business.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(business);
        return parseConfig(json);
    }

    @Transactional(readOnly = true)
    public ExpiryAlertPreviewDto preview(Long businessId) {
        Business business = requireBusiness(businessId);
        ExpiryAlertConfigDto cfg = parseConfig(business.getExpiryNotificationConfig());
        List<String> recipients = resolveRecipients(businessId, cfg);
        List<ExpiryAlertItemDto> items = collectWindow(businessId, cfg, maxThreshold(cfg));
        return ExpiryAlertPreviewDto.builder()
                .mailConfigured(emailService.isConfigured())
                .enabled(cfg.isEnabled())
                .recipients(recipients)
                .items(items)
                .message(items.isEmpty()
                        ? "No hay documentos por vencer en la ventana configurada."
                        : "Se encontraron " + items.size() + " caducidad(es) en los próximos " + maxThreshold(cfg) + " días.")
                .notifyTimes(cfg.getNotifyTimes())
                .notifyHours(cfg.getNotifyHours())
                .build();
    }

    /** Listado para las pantallas de la empresa. No incluye los correos destinatarios. */
    @Transactional(readOnly = true)
    public ExpiryAlertPreviewDto inbox(Long businessId) {
        ExpiryAlertPreviewDto dto = preview(businessId);
        dto.setRecipients(new ArrayList<>());
        return dto;
    }

    /**
     * Avisos de talento humano para la pantalla de inicio: documentos, cursos,
     * tarjetas y contratos. Incluye lo que vence en la ventana configurada y lo
     * que caducó hace como máximo tres días. Lo más viejo no entra.
     */
    @Transactional(readOnly = true)
    public ExpiryAlertPreviewDto inboxTalent(Long businessId) {
        Business business = requireBusiness(businessId);
        ExpiryAlertConfigDto cfg = parseConfig(business.getExpiryNotificationConfig());
        ExpiryAlertConfigDto talent = new ExpiryAlertConfigDto();
        talent.setFleet(false);
        talent.setPersonnelDocuments(true);
        talent.setPersonnelCourses(true);
        talent.setPersonnelCards(true);
        talent.setPersonnelContracts(true);
        LocalDate today = LocalDate.now();
        int ahead = Math.max(10, maxThreshold(cfg));
        List<ExpiryAlertItemDto> items = collectRaw(businessId, talent, today.minusDays(3), today.plusDays(ahead));
        items.removeIf(item -> item.getDaysLeft() < -3);
        items.sort(Comparator.comparingLong(ExpiryAlertItemDto::getDaysLeft)
                .thenComparing(ExpiryAlertItemDto::getModule, Comparator.nullsLast(String::compareTo)));
        return ExpiryAlertPreviewDto.builder()
                .enabled(true)
                .items(items)
                .recipients(new ArrayList<>())
                .message(items.isEmpty()
                        ? "No hay avisos de talento humano en estos días."
                        : items.size() + " aviso(s) de talento humano.")
                .build();
    }

    /**
     * Envía un correo de prueba con el listado actual (no marca umbrales 30/15/7).
     */
    @Transactional
    public ExpiryAlertPreviewDto sendTest(Long businessId) {
        Business business = requireBusiness(businessId);
        ExpiryAlertConfigDto cfg = parseConfig(business.getExpiryNotificationConfig());
        List<String> recipients = resolveRecipients(businessId, cfg);
        List<ExpiryAlertItemDto> items = collectWindow(businessId, cfg, maxThreshold(cfg));
        if (recipients.isEmpty()) {
            return ExpiryAlertPreviewDto.builder()
                    .mailConfigured(emailService.isConfigured())
                    .enabled(cfg.isEnabled())
                    .recipients(recipients)
                    .items(items)
                    .sentCount(0)
                    .message("Agregue al menos un correo o seleccione un usuario antes de enviar.")
                    .build();
        }
        if (!emailService.isConfigured()) {
            return ExpiryAlertPreviewDto.builder()
                    .mailConfigured(false)
                    .enabled(cfg.isEnabled())
                    .recipients(recipients)
                    .items(items)
                    .sentCount(0)
                    .message("Falta el usuario de correo SMTP_USERNAME en este servidor. No es porque la pantalla no esté publicada: sin ese usuario el programa arma la lista y no puede enviar.")
                    .build();
        }
        String subject = expirySubject(business, items.size());
        String html = buildHtml(business, items);
        int sent = 0;
        for (String to : recipients) {
            if (emailService.sendHtml(to, subject, html)) sent++;
        }
        return ExpiryAlertPreviewDto.builder()
                .mailConfigured(true)
                .enabled(cfg.isEnabled())
                .recipients(recipients)
                .items(items)
                .sentCount(sent)
                .message(sent > 0
                        ? "Correo de prueba enviado a " + sent + " destinatario(s)."
                        : emailService.lastFailure())
                .build();
    }

    /**
     * Job real: un aviso por umbral exacto (10, 5 y 0 días) si aún no se envió.
     */
    @Transactional
    public ExpiryAlertPreviewDto runForBusiness(Long businessId) {
        Business business = requireBusiness(businessId);
        return runForBusiness(business, false);
    }

    @Scheduled(cron = "0 0 * * * *", zone = "America/Guayaquil")
    @Transactional
    public void hourlyJob() {
        int hour = ZonedDateTime.now(ZONE).getHour();
        log.info("[ExpiryAlerts] Revisión de las {}", String.format("%02d:00", hour));
        List<Business> businesses = businessRepository.findAll();
        for (Business business : businesses) {
            try {
                ExpiryAlertConfigDto cfg = parseConfig(business.getExpiryNotificationConfig());
                if (!cfg.isEnabled() || !hourMatches(cfg, hour)) continue;
                runForBusiness(business, true, hour);
            } catch (Exception e) {
                log.error("[ExpiryAlerts] Error en empresa {}: {}", business.getId(), e.getMessage());
            }
        }
    }

    private ExpiryAlertPreviewDto runForBusiness(Business business, boolean skipIfDisabled) {
        return runForBusiness(business, skipIfDisabled, ZonedDateTime.now(ZONE).getHour());
    }

    private ExpiryAlertPreviewDto runForBusiness(Business business, boolean skipIfDisabled, int slotHour) {
        ExpiryAlertConfigDto cfg = parseConfig(business.getExpiryNotificationConfig());
        if (skipIfDisabled && !cfg.isEnabled()) {
            return ExpiryAlertPreviewDto.builder()
                    .mailConfigured(emailService.isConfigured())
                    .enabled(false)
                    .message("Avisos desactivados para esta empresa.")
                    .build();
        }
        List<String> recipients = resolveRecipients(business.getId(), cfg);
        List<ExpiryAlertItemDto> due = collectExactThresholds(business.getId(), cfg);
        int skipped = 0;
        List<ExpiryAlertItemDto> toSend = new ArrayList<>();
        for (ExpiryAlertItemDto item : due) {
            boolean already = expiryAlertSentRepository
                    .existsByBusiness_IdAndSourceTypeAndSourceIdAndThresholdDaysAndSlotHour(
                    business.getId(), item.getSourceType(), item.getSourceId(), item.getThreshold(), slotHour);
            if (already) {
                skipped++;
            } else {
                toSend.add(item);
            }
        }
        if (toSend.isEmpty()) {
            return ExpiryAlertPreviewDto.builder()
                    .mailConfigured(emailService.isConfigured())
                    .enabled(cfg.isEnabled())
                    .recipients(recipients)
                    .items(due)
                    .skippedAlreadySent(skipped)
                    .sentCount(0)
                    .message(due.isEmpty()
                            ? "Hoy no hay avisos en 15, 10, 5 días ni el día que caduca."
                            : "Los avisos de hoy ya fueron enviados anteriormente.")
                    .build();
        }
        if (recipients.isEmpty() || !emailService.isConfigured()) {
            return ExpiryAlertPreviewDto.builder()
                    .mailConfigured(emailService.isConfigured())
                    .enabled(cfg.isEnabled())
                    .recipients(recipients)
                    .items(toSend)
                    .skippedAlreadySent(skipped)
                    .sentCount(0)
                    .message(recipients.isEmpty()
                            ? "Hay caducidades, pero no hay destinatarios configurados."
                            : "Hay caducidades, pero SMTP no está configurado.")
                    .build();
        }
        String subject = expirySubject(business, toSend.size());
        String html = buildHtml(business, toSend);
        int sentMails = 0;
        for (String to : recipients) {
            if (emailService.sendHtml(to, subject, html)) sentMails++;
        }
        if (sentMails > 0) {
            LocalDateTime now = LocalDateTime.now();
            for (ExpiryAlertItemDto item : toSend) {
                expiryAlertSentRepository.save(ExpiryAlertSent.builder()
                        .business(business)
                        .sourceType(item.getSourceType())
                        .sourceId(item.getSourceId())
                        .thresholdDays(item.getThreshold())
                        .slotHour(slotHour)
                        .expiryDate(item.getExpiryDate())
                        .sentAt(now)
                        .build());
            }
        }
        return ExpiryAlertPreviewDto.builder()
                .mailConfigured(true)
                .enabled(cfg.isEnabled())
                .recipients(recipients)
                .items(toSend)
                .skippedAlreadySent(skipped)
                .sentCount(sentMails)
                .message(sentMails > 0
                        ? "Se enviaron " + toSend.size() + " aviso(s) a " + sentMails + " destinatario(s)."
                        : (emailService.lastFailure().isBlank() ? "No se pudo enviar el correo." : emailService.lastFailure()))
                .build();
    }

    private List<ExpiryAlertItemDto> collectWindow(Long businessId, ExpiryAlertConfigDto cfg, int maxDays) {
        LocalDate today = LocalDate.now();
        LocalDate to = today.plusDays(maxDays);
        List<ExpiryAlertItemDto> items = collectRaw(businessId, cfg, today, to);
        for (ExpiryAlertItemDto item : items) {
            item.setThreshold(matchingThreshold(cfg, item.getDaysLeft()));
        }
        items.sort(Comparator.comparingLong(ExpiryAlertItemDto::getDaysLeft)
                .thenComparing(ExpiryAlertItemDto::getModule));
        return items;
    }

    private List<ExpiryAlertItemDto> collectExactThresholds(Long businessId, ExpiryAlertConfigDto cfg) {
        LocalDate today = LocalDate.now();
        int max = maxThreshold(cfg);
        List<ExpiryAlertItemDto> window = collectRaw(businessId, cfg, today, today.plusDays(max));
        List<ExpiryAlertItemDto> exact = new ArrayList<>();
        Set<Integer> thresholds = new LinkedHashSet<>(cfg.getThresholds() == null ? DEFAULT_THRESHOLDS : cfg.getThresholds());
        for (ExpiryAlertItemDto item : window) {
            int days = (int) item.getDaysLeft();
            if (thresholds.contains(days)) {
                item.setThreshold(days);
                exact.add(item);
            }
        }
        return exact;
    }

    private List<ExpiryAlertItemDto> collectRaw(Long businessId, ExpiryAlertConfigDto cfg, LocalDate from, LocalDate to) {
        List<ExpiryAlertItemDto> items = new ArrayList<>();
        if (cfg.isFleet()) {
            for (FleetComplianceDocument d : fleetComplianceDocumentRepository.findActiveExpiringBetween(businessId, from, to)) {
                FleetVehicle v = d.getFleetVehicle();
                String placa = v != null && v.getPlaca() != null ? v.getPlaca() : "—";
                String codigo = v != null && v.getCodigoEquipo() != null ? v.getCodigoEquipo() : "";
                String label = d.getEntidadRemitenteName() != null && !d.getEntidadRemitenteName().isBlank()
                        ? d.getEntidadRemitenteName()
                        : (d.getTypeLabel() != null ? d.getTypeLabel() : d.getTypeCode());
                items.add(item("FLEET", d.getId(), "Vehículos y maquinaria",
                        "Unidad " + placa + (codigo.isBlank() ? "" : " (" + codigo + ")"),
                        label, d.getExpiryDate(), from));
            }
        }
        if (cfg.isPersonnelDocuments()) {
            for (BusinessEmployeeDocument d : employeeDocumentRepository.findActiveExpiringBetween(businessId, from, to)) {
                String docName = d.getTypeDocument() != null ? d.getTypeDocument().getName() : "Documento";
                items.add(item("EMP_DOC", d.getId(), "Documentos personales",
                        employeeLabel(d.getBusinessEmployee()), docName, d.getEndDate(), from));
            }
        }
        if (cfg.isPersonnelCourses()) {
            for (BusinessEmployeeCourse d : employeeCourseRepository.findActiveExpiringBetween(businessId, from, to)) {
                String name = d.getCourseCertification() != null ? d.getCourseCertification().getName() : "Curso";
                items.add(item("EMP_COURSE", d.getId(), "Cursos y certificaciones",
                        employeeLabel(d.getBusinessEmployee()), name, d.getExpiryDate(), from));
            }
        }
        if (cfg.isPersonnelCards()) {
            for (BusinessEmployeeCard d : employeeCardRepository.findActiveExpiringBetween(businessId, from, to)) {
                String name = d.getCard() != null ? d.getCard().getName() : "Tarjeta";
                items.add(item("EMP_CARD", d.getId(), "Tarjetas",
                        employeeLabel(d.getBusinessEmployee()), name, d.getExpiryDate(), from));
            }
        }
        if (cfg.isPersonnelContracts()) {
            for (BusinessEmployeeContract d : employeeContractRepository.findActiveExpiringBetween(businessId, from, to)) {
                String name = d.getTypeContract() != null ? d.getTypeContract().getName() : "Contrato";
                items.add(item("EMP_CONTRACT", d.getId(), "Personal · contratos",
                        employeeLabel(d.getBusinessEmployee()), name, d.getEndDate(), from));
            }
        }
        return items;
    }

    private ExpiryAlertItemDto item(String type, Long id, String module, String subject, String document,
                                    LocalDate expiry, LocalDate today) {
        long days = java.time.temporal.ChronoUnit.DAYS.between(today, expiry);
        return ExpiryAlertItemDto.builder()
                .sourceType(type)
                .sourceId(id)
                .module(module)
                .subject(subject)
                .document(document)
                .expiryDate(expiry)
                .daysLeft(days)
                .build();
    }

    private Integer matchingThreshold(ExpiryAlertConfigDto cfg, long daysLeft) {
        List<Integer> th = cfg.getThresholds() == null ? DEFAULT_THRESHOLDS : cfg.getThresholds();
        return th.stream()
                .filter(n -> n != null && daysLeft <= n)
                .min(Integer::compareTo)
                .orElse(th.stream().max(Integer::compareTo).orElse(10));
    }

    private void applySchedule(ExpiryAlertConfigDto dto) {
        int times = dto.getNotifyTimes();
        if (times < 1) times = 1;
        if (times > 3) times = 3;
        dto.setNotifyTimes(times);
        List<String> raw = dto.getNotifyHours() == null ? List.of() : dto.getNotifyHours();
        List<String> hours = new ArrayList<>();
        for (int i = 0; i < times; i++) {
            String h = i < raw.size() ? normalizeHour(raw.get(i)) : null;
            if (h == null) h = DEFAULT_HOURS.get(i);
            if (!hours.contains(h)) hours.add(h);
        }
        while (hours.size() < times) {
            String fill = DEFAULT_HOURS.get(Math.min(hours.size(), DEFAULT_HOURS.size() - 1));
            if (hours.contains(fill)) fill = String.format("%02d:00", (8 + hours.size() * 4) % 24);
            hours.add(fill);
        }
        dto.setNotifyHours(hours);
    }

    private String normalizeHour(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (!s.matches("\\d{1,2}:\\d{2}")) return null;
        String[] p = s.split(":");
        int h = Integer.parseInt(p[0]);
        int m = Integer.parseInt(p[1]);
        if (h < 0 || h > 23 || m != 0) return null;
        return String.format("%02d:00", h);
    }

    private boolean hourMatches(ExpiryAlertConfigDto cfg, int hour) {
        if (cfg.getNotifyHours() == null) return hour == 8;
        String key = String.format("%02d:00", hour);
        return cfg.getNotifyHours().contains(key);
    }

    private List<Integer> normalizeThresholds(List<Integer> raw) {
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>(DEFAULT_THRESHOLDS);
        }
        List<Integer> cleaned = raw.stream()
                .filter(n -> n != null && n >= 0 && n <= 365)
                .distinct()
                .sorted(Comparator.reverseOrder())
                .collect(Collectors.toList());
        if (cleaned.isEmpty() || cleaned.equals(LEGACY_THRESHOLDS) || cleaned.equals(PREVIOUS_THRESHOLDS) || cleaned.equals(WITHOUT_FIVE)) {
            return new ArrayList<>(DEFAULT_THRESHOLDS);
        }
        return cleaned;
    }

    private int maxThreshold(ExpiryAlertConfigDto cfg) {
        if (cfg.getThresholds() == null || cfg.getThresholds().isEmpty()) return 10;
        return cfg.getThresholds().stream().filter(n -> n != null && n >= 0).max(Integer::compareTo).orElse(10);
    }

    private List<String> resolveRecipients(Long businessId, ExpiryAlertConfigDto cfg) {
        Set<String> emails = new LinkedHashSet<>(normalizeEmails(cfg.getEmails()));
        if (cfg.getUserIds() != null && !cfg.getUserIds().isEmpty()) {
            List<User> users = userRepository.findByBusinessIdWithRoles(businessId);
            for (User u : users) {
                if (u.getId() != null && cfg.getUserIds().contains(u.getId())
                        && Boolean.TRUE.equals(u.getActive())
                        && u.getEmail() != null && EMAIL.matcher(u.getEmail().trim()).matches()) {
                    emails.add(u.getEmail().trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        return new ArrayList<>(emails);
    }

    private List<String> normalizeEmails(List<String> raw) {
        if (raw == null) return new ArrayList<>();
        Set<String> out = new LinkedHashSet<>();
        for (String s : raw) {
            if (s == null) continue;
            for (String part : s.split("[,;\\s]+")) {
                String e = part.trim().toLowerCase(Locale.ROOT);
                if (EMAIL.matcher(e).matches()) out.add(e);
            }
        }
        return new ArrayList<>(out);
    }

    private String employeeLabel(BusinessEmployee e) {
        if (e == null) return "Personal";
        String n = ((e.getNombres() == null ? "" : e.getNombres()) + " " +
                (e.getApellidos() == null ? "" : e.getApellidos())).trim();
        if (n.isBlank() && e.getName() != null) n = e.getName();
        String ced = e.getCedula() == null ? "" : e.getCedula();
        return (n.isBlank() ? "Personal" : n) + (ced.isBlank() ? "" : " · " + ced);
    }

    private String businessName(Business b) {
        if (b.getNameShort() != null && !b.getNameShort().isBlank()) return b.getNameShort();
        return b.getName() != null ? b.getName() : "Empresa";
    }

    private String formalName(Business b) {
        if (b.getName() != null && !b.getName().isBlank()) return b.getName().trim();
        if (b.getTradeName() != null && !b.getTradeName().isBlank()) return b.getTradeName().trim();
        return businessName(b);
    }

    private String expirySubject(Business business, int count) {
        String empresa = formalName(business);
        if (count <= 0) {
            return "Aviso de vencimiento de documentos – " + empresa;
        }
        String cantidad = count == 1
                ? "1 documento próximo a caducar"
                : count + " documentos próximos a caducar";
        return "Aviso de vencimiento de documentos – " + empresa + " – " + cantidad;
    }

    private String daysLabel(long days) {
        if (days < 0) {
            long gone = Math.abs(days);
            return gone == 1 ? "Vencido hace 1 día" : "Vencido hace " + gone + " días";
        }
        if (days == 0) return "Vence hoy";
        if (days == 1) return "1 día";
        return days + " días";
    }

    private Business requireBusiness(Long businessId) {
        return businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
    }

    private String buildHtml(Business business, List<ExpiryAlertItemDto> items) {
        String empresa = formalName(business);
        String corte = LocalDate.now(ZONE).format(DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", new Locale("es", "EC")));
        StringBuilder rows = new StringBuilder();
        if (items == null || items.isEmpty()) {
            rows.append("<tr><td colspan='5' style='padding:12px;color:#374151;'>No hay documentos próximos a vencer ni vencidos en este corte.</td></tr>");
        } else {
            for (ExpiryAlertItemDto it : items) {
                rows.append("<tr>")
                        .append("<td style='padding:8px;border-bottom:1px solid #e5e7eb;'>").append(esc(it.getModule())).append("</td>")
                        .append("<td style='padding:8px;border-bottom:1px solid #e5e7eb;'>").append(esc(it.getSubject())).append("</td>")
                        .append("<td style='padding:8px;border-bottom:1px solid #e5e7eb;'>").append(esc(it.getDocument())).append("</td>")
                        .append("<td style='padding:8px;border-bottom:1px solid #e5e7eb;'>")
                        .append(it.getExpiryDate() == null ? "—" : it.getExpiryDate().format(DATE_FMT)).append("</td>")
                        .append("<td style='padding:8px;border-bottom:1px solid #e5e7eb;'>").append(esc(daysLabel(it.getDaysLeft()))).append("</td>")
                        .append("</tr>");
            }
        }
        return "<!DOCTYPE html><html><body style='font-family:Arial,sans-serif;color:#111827;line-height:1.5;'>"
                + "<div style='max-width:760px;margin:0 auto;padding:20px;'>"
                + "<p>Estimados señores de <strong>" + esc(empresa) + "</strong>:</p>"
                + "<p>Reciban un cordial saludo de parte de Improvement Solutions.</p>"
                + "<p>Como parte del control de vigencia de la documentación registrada en nuestro sistema, "
                + "les informamos que los siguientes documentos están próximos a vencer o ya se encuentran vencidos, "
                + "según el corte del <strong>" + esc(corte) + "</strong>:</p>"
                + "<table style='width:100%;border-collapse:collapse;font-size:13px;margin:16px 0;'>"
                + "<thead><tr style='background:#0f3d3a;color:#fff;'>"
                + "<th style='padding:8px;text-align:left;'>Módulo</th>"
                + "<th style='padding:8px;text-align:left;'>Referencia</th>"
                + "<th style='padding:8px;text-align:left;'>Documento</th>"
                + "<th style='padding:8px;text-align:left;'>Fecha de vencimiento</th>"
                + "<th style='padding:8px;text-align:left;'>Días restantes</th>"
                + "</tr></thead><tbody>"
                + rows
                + "</tbody></table>"
                + "<p>Les solicitamos gestionar la renovación o actualización de estos documentos antes de su fecha de vencimiento "
                + "y cargar la nueva versión en el sistema. Así se mantiene el cumplimiento legal y se evitan observaciones en auditorías o inspecciones.</p>"
                + "<p>Si algún documento ya fue renovado, por favor actualícenlo en la plataforma para que deje de aparecer en este aviso.</p>"
                + "<p style='margin-top:24px;'>Atentamente,</p>"
                + "<p style='margin:0;'><strong>Improvement Solutions</strong><br>Sistema de Gestión QHSE</p>"
                + "</div></body></html>";
    }

    private String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
