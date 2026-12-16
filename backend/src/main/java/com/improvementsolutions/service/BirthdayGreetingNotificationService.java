package com.improvementsolutions.service;

import com.improvementsolutions.dto.birthday.BirthdaySendResultDto;
import com.improvementsolutions.dto.birthday.BirthdayUpcomingDto;
import com.improvementsolutions.dto.birthday.BirthdayUpcomingItemDto;
import com.improvementsolutions.model.BirthdayGreetingMailSent;
import com.improvementsolutions.model.Business;
import com.improvementsolutions.model.BusinessEmployee;
import com.improvementsolutions.repository.BirthdayGreetingMailSentRepository;
import com.improvementsolutions.repository.BusinessEmployeeRepository;
import com.improvementsolutions.repository.BusinessRepository;
import com.improvementsolutions.storage.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class BirthdayGreetingNotificationService {

    public static final int UPCOMING_DAYS = 10;
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
    private static final Pattern EMAIL = Pattern.compile("^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$", Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter DM = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final BusinessRepository businessRepository;
    private final BusinessEmployeeRepository employeeRepository;
    private final BirthdayGreetingMailSentRepository sentRepository;
    private final EmailService emailService;
    private final GreetingCardService greetingCardService;
    private final GreetingCardImageService greetingCardImageService;
    private final StorageService storageService;

    public LocalDate today() {
        return LocalDate.now(ZONE);
    }

    public String resolvePhrase(Business business) {
        String name = companyName(business);
        String custom = business.getBirthdayGreetingMessage();
        if (custom != null && !custom.isBlank()) {
            return applyCompanyName(custom.trim(), name);
        }
        return "De parte de todo el equipo de " + name
                + ", te deseamos un día lleno de alegría y muchos éxitos. "
                + "Que este nuevo año de vida venga acompañado de grandes momentos y nuevas oportunidades.\n\n"
                + "¡Muchas felicidades!";
    }

    public String applyCompanyName(String phrase, String name) {
        if (phrase == null) return "";
        String n = name == null || name.isBlank() ? "la empresa" : name;
        return phrase.replace("[Nombre de la empresa]", n)
                .replace("[nombre de la empresa]", n)
                .replace("[empresa]", n);
    }

    @Transactional(readOnly = true)
    public BirthdayUpcomingDto upcoming(Long businessId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        BirthdayUpcomingDto out = new BirthdayUpcomingDto();
        out.setEnabled(Boolean.TRUE.equals(business.getBirthdayGreetingEnabled()));
        out.setMailConfigured(emailService.isConfigured());
        out.setCompanyName(companyName(business));
        out.setCompanyEmail(blank(business.getEmail()));
        out.setCompanyHasEmail(isEmail(business.getEmail()));
        out.setAnniversaryEnabled(greetingCardService.anniversaryEnabled(businessId));
        out.setMessage(resolvePhrase(business));
        LocalDate today = today();
        String phrase = resolvePhrase(business);
        List<BirthdayUpcomingItemDto> items = new ArrayList<>();
        for (BusinessEmployee e : employeeRepository.findActiveWithBirthDate(businessId)) {
            LocalDate next = nextBirthday(e.getDateBirth().toLocalDate(), today);
            if (next == null) continue;
            long days = ChronoUnit.DAYS.between(today, next);
            if (days < 0 || days > UPCOMING_DAYS) continue;
            BirthdayUpcomingItemDto row = new BirthdayUpcomingItemDto();
            row.setId(e.getId());
            row.setFullName(fullName(e));
            row.setEmail(e.getEmail());
            row.setPosition(e.getPosition());
            row.setPhoto(e.getImagePath() != null && !e.getImagePath().isBlank() ? e.getImagePath() : e.getImage());
            row.setBirthDayMonth(e.getDateBirth().toLocalDate().format(DM));
            row.setNextDate(next.format(FULL));
            row.setDaysLeft((int) days);
            row.setAgeTurning(Period.between(e.getDateBirth().toLocalDate(), next).getYears());
            row.setHasEmail(isEmail(e.getEmail()));
            row.setCompanyEmail(out.getCompanyEmail());
            row.setCompanyHasEmail(out.isCompanyHasEmail());
            row.setEmailsSentToday(Math.min(2, sentRepository.countByEmployeeIdAndSentDateAndSlotNot(e.getId(), today, 9)));
            if (days == 0) row.setPhrase(phrase);
            items.add(row);
        }
        items.sort(Comparator.comparingInt(BirthdayUpcomingItemDto::getDaysLeft)
                .thenComparing(BirthdayUpcomingItemDto::getFullName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        out.setItems(items);
        out.setInfo(items.isEmpty()
                ? "No hay cumpleaños en los próximos " + UPCOMING_DAYS + " días."
                : items.size() + " cumpleaños en los próximos " + UPCOMING_DAYS + " días.");
        List<BirthdayUpcomingItemDto> anniversaries = new ArrayList<>();
        for (BusinessEmployee e : employeeRepository.findByBusinessId(businessId)) {
            if (e.getFechaIngreso() == null) continue;
            if (Boolean.FALSE.equals(e.getActive())) continue;
            if (e.getStatus() != null && "INACTIVO".equalsIgnoreCase(e.getStatus())) continue;
            LocalDate next = nextBirthday(e.getFechaIngreso(), today);
            if (next == null) continue;
            long days = ChronoUnit.DAYS.between(today, next);
            if (days < 0 || days > UPCOMING_DAYS) continue;
            int years = Period.between(e.getFechaIngreso(), next).getYears();
            if (years < 1) continue;
            BirthdayUpcomingItemDto row = new BirthdayUpcomingItemDto();
            row.setId(e.getId());
            row.setFullName(fullName(e));
            row.setEmail(e.getEmail());
            row.setPosition(e.getPosition() == null ? "" : e.getPosition().trim());
            row.setPhoto(e.getImagePath() != null && !e.getImagePath().isBlank() ? e.getImagePath() : e.getImage());
            row.setBirthDayMonth(e.getFechaIngreso().format(DM));
            row.setNextDate(next.format(FULL));
            row.setDaysLeft((int) days);
            row.setAgeTurning(years);
            row.setHasEmail(isEmail(e.getEmail()));
            row.setCompanyEmail(out.getCompanyEmail());
            row.setCompanyHasEmail(out.isCompanyHasEmail());
            row.setEmailsSentToday(sentRepository.existsByEmployeeIdAndSentDateAndSlot(e.getId(), today, 8) ? 1 : 0);
            if (days == 0) row.setPhrase("Por cumplir " + years + (years == 1 ? " año" : " años") + " en " + companyName(business) + ".");
            anniversaries.add(row);
        }
        anniversaries.sort(Comparator.comparingInt(BirthdayUpcomingItemDto::getDaysLeft)
                .thenComparing(BirthdayUpcomingItemDto::getFullName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        out.setAnniversaries(anniversaries);
        out.setAnniversaryInfo(anniversaries.isEmpty()
                ? "No hay aniversarios de servicio en los próximos " + UPCOMING_DAYS + " días."
                : anniversaries.size() + " aniversarios en los próximos " + UPCOMING_DAYS + " días.");
        return out;
    }

    public int currentSlot() {
        int hour = LocalTime.now(ZONE).getHour();
        return hour < 15 ? 1 : 2;
    }

    /** Mañana 08:00 Ecuador. */
    @Scheduled(cron = "0 0 8 * * *", zone = "America/Guayaquil")
    public void morningRun() {
        runAllEnabled(1);
        runAnniversaries();
    }

    /** Tarde 15:00 Ecuador. */
    @Scheduled(cron = "0 0 15 * * *", zone = "America/Guayaquil")
    public void afternoonRun() {
        runAllEnabled(2);
    }

    /** Si el servidor arrancó después de la hora, completa el turno pendiente. */
    @Scheduled(cron = "0 */15 * * * *", zone = "America/Guayaquil")
    public void catchUp() {
        int hour = LocalTime.now(ZONE).getHour();
        if (hour >= 8) runAllEnabled(1);
        if (hour >= 15) runAllEnabled(2);
    }

    public void runAllEnabled(int slot) {
        log.info("[BirthdayMail] Inicio envío slot {}", slot);
        for (Business b : businessRepository.findAll()) {
            if (!Boolean.TRUE.equals(b.getBirthdayGreetingEnabled())) continue;
            try {
                sendSlot(b.getId(), slot, false);
            } catch (Exception e) {
                log.error("[BirthdayMail] Empresa {}: {}", b.getId(), e.getMessage());
            }
        }
    }

    public BirthdaySendResultDto sendNow(Long businessId) {
        return sendSlot(businessId, currentSlot(), false);
    }

    public BirthdaySendResultDto sendSlot(Long businessId, int slot, boolean force) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        BirthdaySendResultDto res = new BirthdaySendResultDto();
        if (!Boolean.TRUE.equals(business.getBirthdayGreetingEnabled()) && !force) {
            res.setMessage("Active primero la felicitación de cumpleaños y guarde.");
            return res;
        }
        if (!emailService.isConfigured()) {
            res.setMessage("El correo SMTP no está configurado en el servidor.");
            return res;
        }
        LocalDate today = today();
        String phrase = resolvePhrase(business);
        int sent = 0, skipped = 0, failed = 0;
        for (BusinessEmployee e : employeeRepository.findActiveBirthdaysOnDay(
                businessId, today.getMonthValue(), today.getDayOfMonth())) {
            if (recipients(business, e).isEmpty()) {
                skipped++;
                continue;
            }
            if (sentRepository.existsByEmployeeIdAndSentDateAndSlot(e.getId(), today, slot)) {
                skipped++;
                continue;
            }
            String subject = "¡Feliz cumpleaños, " + firstName(e) + "!";
            byte[] card = greetingCard(business, e, "birthday", fullName(e), phrase, "", roleOf(e));
            String html = card.length > 0
                    ? cardHtml(companyName(business), phrase)
                    : buildHtml(business, fullName(e), phrase);
            boolean ok = sendGreeting(recipients(business, e), subject, html, card);
            if (!ok) {
                failed++;
                continue;
            }
            try {
                sentRepository.save(BirthdayGreetingMailSent.builder()
                        .businessId(business.getId())
                        .employeeId(e.getId())
                        .sentDate(today)
                        .slot(slot)
                        .emailTo(isEmail(e.getEmail()) ? e.getEmail().trim() : business.getEmail().trim())
                        .sentAt(LocalDateTime.now(ZONE))
                        .build());
                sent++;
            } catch (Exception dup) {
                log.warn("[BirthdayMail] Ya registrado empleado {} slot {}: {}", e.getId(), slot, dup.getMessage());
                skipped++;
            }
        }
        res.setSent(sent);
        res.setSkipped(skipped);
        res.setFailed(failed);
        String turno = slot == 1 ? "mañana (08:00)" : "tarde (15:00)";
        if (sent > 0) {
            res.setMessage("Se envió la felicitación al correo del trabajador y al de la empresa (" + sent + ") · turno " + turno + ".");
        } else {
            res.setMessage("No se envió correo: sin cumpleañeros hoy, sin email propio, o ya se envió este turno " + turno + ".");
        }
        return res;
    }

    public void runAnniversaries() {
        LocalDate today = today();
        for (Business business : businessRepository.findAll()) {
            if (!greetingCardService.anniversaryEnabled(business.getId())) continue;
            try {
                sendAnniversaries(business, today);
            } catch (Exception e) {
                log.error("[AnniversaryMail] Empresa {}: {}", business.getId(), e.getMessage());
            }
        }
    }

    private void sendAnniversaries(Business business, LocalDate today) {
        if (!emailService.isConfigured()) return;
        String placement = greetingCardService.placement(business.getId(), "anniversary");
        for (BusinessEmployee e : employeeRepository.findActiveAnniversariesOnDay(
                business.getId(), today.getMonthValue(), today.getDayOfMonth())) {
            if (e.getFechaIngreso() == null) continue;
            int years = Period.between(e.getFechaIngreso(), today).getYears();
            if (years < 1) continue;
            if (sentRepository.existsByEmployeeIdAndSentDateAndSlot(e.getId(), today, 8)) continue;
            String yearsLabel = years + (years == 1 ? " año" : " años");
            String phrase = anniversaryPhrase(placement, companyName(business), yearsLabel);
            byte[] card = greetingCard(business, e, "anniversary", fullName(e), phrase, yearsLabel, roleOf(e));
            String subject = "Aniversario de servicio, " + firstName(e);
            String html = card.length > 0 ? cardHtml(companyName(business), phrase) : buildHtml(business, fullName(e), phrase);
            if (!sendGreeting(recipients(business, e), subject, html, card)) continue;
            try {
                sentRepository.save(BirthdayGreetingMailSent.builder()
                        .businessId(business.getId())
                        .employeeId(e.getId())
                        .sentDate(today)
                        .slot(8)
                        .emailTo(e.getEmail() == null ? "" : e.getEmail().trim())
                        .sentAt(LocalDateTime.now(ZONE))
                        .build());
            } catch (Exception dup) {
                log.warn("[AnniversaryMail] Ya registrado empleado {}: {}", e.getId(), dup.getMessage());
            }
        }
    }

    private boolean sendGreeting(Set<String> recipients, String subject, String html, byte[] card) {
        if (recipients.isEmpty()) return false;
        boolean any = false;
        for (String to : recipients) {
            boolean ok = card != null && card.length > 0
                    ? emailService.sendCard(to, subject, html, card)
                    : emailService.sendHtml(to, subject, html);
            any = any || ok;
        }
        return any;
    }

    private Set<String> recipients(Business business, BusinessEmployee employee) {
        Set<String> to = new LinkedHashSet<>();
        if (isEmail(employee.getEmail())) to.add(employee.getEmail().trim());
        if (isEmail(business.getEmail())) to.add(business.getEmail().trim());
        return to;
    }

    public static final class CardView {
        public final byte[] png;
        public final boolean hasPerson;
        public final boolean borrowed;

        public CardView(byte[] png, boolean hasPerson, boolean borrowed) {
            this.png = png;
            this.hasPerson = hasPerson;
            this.borrowed = borrowed;
        }
    }

    @Transactional(readOnly = true)
    public CardView preview(Long businessId, String kind, Long employeeId) {
        return preview(businessId, kind, employeeId, null, null);
    }

    @Transactional(readOnly = true)
    public CardView preview(Long businessId, String kind, Long employeeId, String placementOverride, Integer slot) {
        if (!"birthday".equals(kind) && !"anniversary".equals(kind)) {
            throw new IllegalArgumentException("El tipo de felicitación no es válido.");
        }
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada"));
        BusinessEmployee employee = pickPreviewEmployee(businessId, employeeId);
        String name = employee == null ? "Nombre del trabajador" : fullName(employee);
        String role = employee == null ? "" : roleOf(employee);
        String years = "anniversary".equals(kind) ? serviceYears(employee) : "";
        String storedPlacement = placementOverride != null && placementOverride.trim().startsWith("[")
                ? placementOverride
                : greetingCardService.placement(businessId, kind);
        String phrase = "anniversary".equals(kind)
                ? anniversaryPhrase(storedPlacement, companyName(business), years)
                : resolvePhrase(business);
        if (placementOverride != null && placementOverride.trim().startsWith("[")) {
            phrase = messageFromPlacement(placementOverride, phrase, companyName(business));
        }
        byte[] png = greetingCard(business, employee, kind, name, phrase, years, role, storedPlacement, slot);
        boolean own = employee != null && employee.getBusiness() != null && businessId.equals(employee.getBusiness().getId());
        return new CardView(png, employee != null && employee.getDateBirth() != null, employee != null && !own);
    }

    private BusinessEmployee pickPreviewEmployee(Long businessId, Long employeeId) {
        if (employeeId != null) {
            return employeeRepository.findById(employeeId)
                    .filter(employee -> employee.getBusiness() != null && businessId.equals(employee.getBusiness().getId()))
                    .orElse(null);
        }
        BusinessEmployee own = soonestBirthday(employeeRepository.findByBusinessId(businessId));
        if (own != null) return own;
        return soonestBirthday(employeeRepository.findAll());
    }

    private BusinessEmployee soonestBirthday(List<BusinessEmployee> people) {
        LocalDate today = today();
        BusinessEmployee soonest = null;
        BusinessEmployee soonestWithPhoto = null;
        long soonestDays = Long.MAX_VALUE;
        long photoDays = Long.MAX_VALUE;
        for (BusinessEmployee employee : people) {
            if (!plausibleBirth(employee, today)) continue;
            LocalDate next = nextBirthday(employee.getDateBirth().toLocalDate(), today);
            if (next == null) continue;
            long days = ChronoUnit.DAYS.between(today, next);
            if (days < soonestDays) {
                soonestDays = days;
                soonest = employee;
            }
            if (hasStoredImage(employee) && days < photoDays) {
                photoDays = days;
                soonestWithPhoto = employee;
            }
        }
        if (soonestWithPhoto != null) return soonestWithPhoto;
        return soonest;
    }

    private boolean plausibleBirth(BusinessEmployee employee, LocalDate today) {
        if (employee.getDateBirth() == null) return false;
        LocalDate birth = employee.getDateBirth().toLocalDate();
        if (birth.getYear() < 1940) return false;
        int age = Period.between(birth, today).getYears();
        return age >= 15 && age <= 90;
    }

    private String yearsNumber(BusinessEmployee employee, String kind) {
        if (!"anniversary".equals(kind)) return "";
        if (employee == null || employee.getFechaIngreso() == null) return "1";
        int n = Period.between(employee.getFechaIngreso(), today()).getYears();
        return String.valueOf(Math.max(1, n));
    }

    private String yearsLabel(BusinessEmployee employee, String kind, String fallback) {
        if (!"anniversary".equals(kind)) return fallback == null ? "" : fallback;
        String number = yearsNumber(employee, kind);
        if (number.isBlank()) return fallback == null ? "" : fallback;
        return number + ("1".equals(number) ? " año" : " años");
    }

    private String talentoHumano(Long businessId) {
        for (BusinessEmployee employee : employeeRepository.findByBusinessId(businessId)) {
            String position = employee.getPosition();
            if ((position == null || position.isBlank()) && employee.getPositionEntity() != null) {
                position = employee.getPositionEntity().getName();
            }
            if (position == null) continue;
            String text = position.toLowerCase();
            if (text.contains("talento") || text.contains("recursos humanos") || text.contains("rrhh")) {
                return fullName(employee);
            }
        }
        return "";
    }

    private void putIssueDate(Map<String, String> values, Business business) {
        LocalDate today = today();
        String ciudad = business.getCity() == null ? "" : business.getCity().trim();
        String dia = String.valueOf(today.getDayOfMonth());
        String mes = monthName(today.getMonthValue());
        String ano = String.valueOf(today.getYear());
        String fecha = dia + " de " + mes + " de " + ano;
        values.put("#ciudad", ciudad);
        values.put("#dia", dia);
        values.put("#mes", mes);
        values.put("#ano", ano);
        values.put("#lugarFecha", ciudad.isBlank() ? fecha : ciudad + ", " + fecha);
    }

    private String blank(String value) {
        return value == null ? "" : value.trim();
    }

    private String serviceYears(BusinessEmployee employee) {
        if (employee == null || employee.getFechaIngreso() == null) return "1 año";
        int years = Period.between(employee.getFechaIngreso(), today()).getYears();
        if (years < 1) years = 1;
        return years + (years == 1 ? " año" : " años");
    }

    private String birthdayWhen(BusinessEmployee employee) {
        if (employee == null || employee.getDateBirth() == null) return "";
        LocalDate birth = employee.getDateBirth().toLocalDate();
        LocalDate next = nextBirthday(birth, today());
        int age = next == null ? 0 : Period.between(birth, next).getYears();
        return birth.getDayOfMonth() + " de " + monthName(birth.getMonthValue())
                + (age > 0 ? "\n" + age + (age == 1 ? " año" : " años") : "");
    }

    private String monthName(int month) {
        String[] names = {
                "", "enero", "febrero", "marzo", "abril", "mayo", "junio",
                "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
        };
        return month >= 1 && month <= 12 ? names[month] : "";
    }

    private boolean hasStoredImage(BusinessEmployee employee) {
        return (employee.getImagePath() != null && !employee.getImagePath().isBlank())
                || (employee.getImage() != null && !employee.getImage().isBlank() && !employee.getImage().startsWith("data:"));
    }

    private byte[] greetingCard(Business business, BusinessEmployee employee, String kind, String fullName, String phrase, String years, String role) {
        return greetingCard(business, employee, kind, fullName, phrase, years, role, null, null);
    }

    private byte[] greetingCard(Business business, BusinessEmployee employee, String kind, String fullName, String phrase, String years, String role, String placementOverride, Integer slot) {
        String placement = placementOverride != null && !placementOverride.isBlank()
                ? placementOverride
                : greetingCardService.placement(business.getId(), kind);
        boolean hasFile = slot != null || greetingCardService.filePath(business.getId(), kind) != null;
        if ((placement == null || placement.isBlank()) && !hasFile) {
            return new byte[0];
        }
        Map<String, String> values = new LinkedHashMap<>();
        values.put("name", fullName);
        values.put("message", phrase);
        values.put("company", companyName(business));
        values.put("years", years);
        String yearsNumber = yearsNumber(employee, kind);
        String yearsLabel = yearsLabel(employee, kind, years);
        values.put("#anos", yearsLabel);
        values.put("#numero", yearsNumber);
        values.put("#empresa", companyName(business));
        values.put("#representante", blank(business.getLegalRepresentative()));
        values.put("#talento", talentoHumano(business.getId()));
        putIssueDate(values, business);
        if ("birthday".equals(kind)) values.put("date", birthdayWhen(employee));
        else values.put("date", values.get("#lugarFecha"));
        if (role != null && !role.isBlank()) values.put("role", role);
        Resource background = null;
        try {
            background = slot != null
                    ? greetingCardService.loadFile(business.getId(), kind, slot)
                    : greetingCardService.loadActiveFile(business.getId(), kind);
        } catch (Exception ignored) {
            background = null;
        }
        boolean showPhoto = !"birthday".equals(kind) || !Boolean.FALSE.equals(business.getBirthdayGreetingShowPhoto());
        BufferedImage photo = showPhoto && employee != null
                ? readStoredImage(firstPath(employee.getImagePath(), employee.getImage()), "profiles")
                : null;
        BufferedImage logo = readStoredImage(business.getLogo(), "logos");
        return greetingCardImageService.render(placement, background, values, photo, logo);
    }

    private String firstPath(String preferred, String fallback) {
        if (preferred != null && !preferred.isBlank()) return preferred;
        return fallback;
    }

    private BufferedImage readStoredImage(String path, String directory) {
        if (path == null || path.isBlank() || path.startsWith("data:") || path.startsWith("http")) return null;
        String normalized = path.replace('\\', '/').replaceFirst("^/+", "");
        try {
            Resource resource = normalized.contains("/")
                    ? storageService.loadAsResource(normalized)
                    : storageService.loadAsResource(directory, normalized);
            try (InputStream in = resource.getInputStream()) {
                return ImageIO.read(in);
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private String messageFromPlacement(String placement, String fallback, String company) {
        String sample = sampleOf(placement, "message");
        if (sample == null || sample.isBlank()) return fallback;
        return sample.replace("[Nombre de la empresa]", company).replace("[empresa]", company);
    }

    private String sampleOf(String placement, String key) {
        if (placement == null) return null;
        int mark = placement.indexOf("\"key\":\"" + key + "\"");
        if (mark < 0) return null;
        int sampleAt = placement.indexOf("\"sample\":\"", mark);
        if (sampleAt < 0) return null;
        int start = sampleAt + 10;
        int end = placement.indexOf("\"", start);
        return end > start ? placement.substring(start, end) : null;
    }

    private String anniversaryPhrase(String placement, String company, String years) {
        String sample = "Gracias por " + years + " en " + company + ". Tu trabajo hace la diferencia.";
        if (placement != null && placement.contains("\"key\":\"message\"")) {
            int mark = placement.indexOf("\"key\":\"message\"");
            int sampleAt = placement.indexOf("\"sample\":\"", mark);
            if (sampleAt > 0) {
                int start = sampleAt + 10;
                int end = placement.indexOf("\"", start);
                if (end > start) sample = placement.substring(start, end);
            }
        }
        return sample.replace("[Nombre de la empresa]", company).replace("[empresa]", company).replace("[años]", years);
    }

    private String cardHtml(String company, String phrase) {
        return "<!DOCTYPE html><html><body style='margin:0;background:#f8fafc;'>"
                + "<div style='max-width:420px;margin:16px auto;font-family:Arial,sans-serif;color:#0f172a;'>"
                + "<img src='cid:greeting-card' alt='Felicitación' style='width:100%;border-radius:16px;display:block;'>"
                + "<p style='line-height:1.5;font-size:15px;'>" + esc(phrase).replace("\n", "<br>") + "</p>"
                + "<p style='font-size:12px;color:#64748b;'>" + esc(company) + "</p>"
                + "</div></body></html>";
    }

    public String companyName(Business b) {
        if (b.getTradeName() != null && !b.getTradeName().isBlank()) return b.getTradeName().trim();
        return b.getName() != null ? b.getName().trim() : "la empresa";
    }

    private LocalDate nextBirthday(LocalDate birth, LocalDate today) {
        if (birth == null) return null;
        int year = today.getYear();
        LocalDate next = safeDate(year, birth.getMonthValue(), birth.getDayOfMonth());
        if (next.isBefore(today)) {
            next = safeDate(year + 1, birth.getMonthValue(), birth.getDayOfMonth());
        }
        return next;
    }

    private LocalDate safeDate(int year, int month, int day) {
        try {
            return LocalDate.of(year, month, day);
        } catch (DateTimeException e) {
            return LocalDate.of(year, month, 28);
        }
    }

    private String roleOf(BusinessEmployee e) {
        if (e.getPosition() != null && !e.getPosition().isBlank()) return e.getPosition().trim();
        if (e.getPositionEntity() != null && e.getPositionEntity().getName() != null && !e.getPositionEntity().getName().isBlank()) {
            return e.getPositionEntity().getName().trim();
        }
        return "";
    }

    private String fullName(BusinessEmployee e) {
        String n = (nz(e.getNombres()) + " " + nz(e.getApellidos())).trim();
        if (!n.isEmpty()) return n;
        return e.getName() != null && !e.getName().isBlank() ? e.getName().trim() : "Colaborador";
    }

    private String firstName(BusinessEmployee e) {
        String n = nz(e.getNombres());
        if (!n.isEmpty()) return n.split("\\s+")[0];
        return fullName(e).split("\\s+")[0];
    }

    private String nz(String s) {
        return s == null ? "" : s.trim();
    }

    private boolean isEmail(String s) {
        return s != null && EMAIL.matcher(s.trim()).matches();
    }

    private String buildHtml(Business business, String fullName, String phrase) {
        String company = esc(companyName(business));
        String body = esc(phrase).replace("\n", "<br>");
        return "<!DOCTYPE html><html><body style='margin:0;background:#f8fafc;font-family:Georgia,serif;color:#1e293b;'>"
                + "<div style='max-width:640px;margin:0 auto;padding:24px;'>"
                + "<div style='background:linear-gradient(180deg,#fffaf3,#f7efe3);border:1px solid #e8d7b0;border-radius:16px;padding:28px;'>"
                + "<p style='margin:0 0 8px;letter-spacing:.08em;text-transform:uppercase;color:#1e3a8a;font-weight:700;font-family:Arial,sans-serif;font-size:12px;'>"
                + company + "</p>"
                + "<h1 style='margin:0 0 6px;color:#1e3a8a;font-size:26px;'>¡Feliz cumpleaños,</h1>"
                + "<h2 style='margin:0 0 16px;color:#b45309;font-size:28px;'>" + esc(fullName) + "!</h2>"
                + "<p style='margin:0 0 16px;line-height:1.6;font-size:16px;'>" + body + "</p>"
                + "<p style='margin:0;font-style:italic;color:#475569;'>Con cariño, todo el equipo de " + company + ".</p>"
                + "</div>"
                + "<p style='margin:16px 0 0;font-size:11px;color:#94a3b8;font-family:Arial,sans-serif;'>Improvement Solutions · felicitación automática</p>"
                + "</div></body></html>";
    }

    private String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
