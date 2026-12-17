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

    /** Reconocimiento cuando el diseño guardado no trae los textos. */
    private static final String DEFAULT_ANNIVERSARY = "["
            + "{\"key\":\"photo\",\"x\":6,\"y\":16,\"w\":24,\"h\":46,\"shape\":\"rounded\"},"
            + "{\"key\":\"years\",\"x\":12,\"y\":50,\"w\":13,\"h\":18,\"fontSize\":16,\"bold\":true,\"color\":\"#ffffff\",\"align\":\"center\",\"backgroundColor\":\"#1d4ed8\",\"framed\":true,\"borderColor\":\"#f59e0b\",\"frame\":\"pill\",\"sample\":\"Años\"},"
            + "{\"key\":\"titleLine\",\"x\":42,\"y\":6,\"w\":28,\"h\":4,\"fontSize\":11,\"bold\":true,\"color\":\"#c2410c\",\"align\":\"left\",\"sample\":\"RECONOCIMIENTO\"},"
            + "{\"key\":\"logo\",\"x\":78,\"y\":4,\"w\":16,\"h\":8},"
            + "{\"key\":\"title\",\"x\":42,\"y\":12,\"w\":50,\"h\":10,\"fontSize\":34,\"bold\":true,\"color\":\"#1d4ed8\",\"align\":\"left\",\"sample\":\"Años de servicio\"},"
            + "{\"key\":\"extra3\",\"x\":42,\"y\":24,\"w\":50,\"h\":5,\"fontSize\":13,\"color\":\"#334155\",\"align\":\"left\",\"sample\":\"Se otorga el presente reconocimiento a\"},"
            + "{\"key\":\"name\",\"x\":42,\"y\":30,\"w\":50,\"h\":7,\"fontSize\":20,\"bold\":true,\"color\":\"#0f172a\",\"align\":\"left\"},"
            + "{\"key\":\"role\",\"x\":42,\"y\":38,\"w\":28,\"h\":4,\"fontSize\":12,\"bold\":true,\"color\":\"#ea580c\",\"align\":\"left\"},"
            + "{\"key\":\"message\",\"x\":42,\"y\":44,\"w\":50,\"h\":16,\"fontSize\":13,\"color\":\"#334155\",\"align\":\"left\"},"
            + "{\"key\":\"company\",\"x\":42,\"y\":62,\"w\":40,\"h\":5,\"fontSize\":13,\"bold\":true,\"color\":\"#1d4ed8\",\"align\":\"left\"},"
            + "{\"key\":\"extra1\",\"x\":42,\"y\":74,\"w\":22,\"h\":10,\"fontSize\":12,\"color\":\"#0f172a\",\"align\":\"center\",\"sample\":\"[Nombre del representante]\\nGerente General\"},"
            + "{\"key\":\"extra2\",\"x\":68,\"y\":74,\"w\":24,\"h\":10,\"fontSize\":12,\"color\":\"#0f172a\",\"align\":\"center\",\"sample\":\"[Nombre de talento humano]\\nTalento Humano\"},"
            + "{\"key\":\"date\",\"x\":42,\"y\":88,\"w\":50,\"h\":5,\"fontSize\":12,\"color\":\"#64748b\",\"align\":\"center\",\"sample\":\"[Ciudad], [día] de [mes] de [año]\"}"
            + "]";
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
    private static final Pattern EMAIL = Pattern.compile("^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$", Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter DM = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final BusinessRepository businessRepository;
    private final BusinessEmployeeRepository employeeRepository;
    private final BirthdayGreetingMailSentRepository sentRepository;
    private final EmailService emailService;
    private final ExpiryNotificationService expiryNotificationService;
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
        List<String> notices = noticeEmails(businessId);
        out.setNoticeEmails(notices);
        out.setCompanyEmail(String.join(", ", notices));
        out.setCompanyHasEmail(!notices.isEmpty());
        out.setAnniversaryEnabled(greetingCardService.anniversaryEnabled(businessId));
        out.setMessage(resolvePhrase(business));
        LocalDate today = today();
        String phrase = resolvePhrase(business);
        List<BirthdayUpcomingItemDto> items = new ArrayList<>();
        for (BusinessEmployee e : employeeRepository.findActiveWithBirthDate(businessId)) {
            LocalDate next = nextBirthday(e.getDateBirth().toLocalDate(), today);
            if (next == null) continue;
            long days = ChronoUnit.DAYS.between(today, next);
            if (days < 0) continue;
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
        items = keepNextDates(items, 3);
        out.setItems(items);
        out.setInfo(items.isEmpty()
                ? "Esta empresa no tiene trabajadores con fecha de nacimiento."
                : "Los 3 cumpleaños más próximos. Si varios caen el mismo día, salen todos. Al pasar la fecha se quitan.");
        List<BirthdayUpcomingItemDto> anniversaries = new ArrayList<>();
        for (BusinessEmployee e : employeeRepository.findByBusinessId(businessId)) {
            if (e.getFechaIngreso() == null) continue;
            if (Boolean.FALSE.equals(e.getActive())) continue;
            if (e.getStatus() != null && "INACTIVO".equalsIgnoreCase(e.getStatus())) continue;
            LocalDate next = nextBirthday(e.getFechaIngreso(), today);
            if (next == null) continue;
            long days = ChronoUnit.DAYS.between(today, next);
            if (days < 0) continue;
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
        anniversaries = keepNextDates(anniversaries, 3);
        out.setAnniversaries(anniversaries);
        out.setAnniversaryInfo(anniversaries.isEmpty()
                ? "Esta empresa no tiene trabajadores con fecha de ingreso."
                : "Los 3 aniversarios más próximos. Si varios caen el mismo día, salen todos. Al pasar la fecha se quitan.");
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

    /** Manda la tarjeta del más próximo al correo que indiquen, sin marcar el envío del día real. */
    @Transactional(readOnly = true)
    public BirthdaySendResultDto sendTest(Long businessId, String kind, String toEmail) {
        BirthdaySendResultDto res = new BirthdaySendResultDto();
        if (!"birthday".equals(kind) && !"anniversary".equals(kind)) {
            res.setMessage("Elige cumpleaños o aniversario.");
            return res;
        }
        if (!isEmail(toEmail)) {
            res.setMessage("Escribe un correo de prueba válido.");
            return res;
        }
        if (!emailService.isConfigured()) {
            res.setMessage("El correo del servidor no está configurado. En esta computadora no sale el envío.");
            return res;
        }
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada"));
        BusinessEmployee employee = pickPreviewEmployee(businessId, null, kind);
        String name = employee == null ? "Nombre del trabajador" : fullName(employee);
        String role = employee == null ? "" : roleOf(employee);
        String years = "anniversary".equals(kind) ? serviceYears(employee) : "";
        String placement = greetingCardService.placement(businessId, kind);
        String phrase = "anniversary".equals(kind)
                ? anniversaryPhrase(placement, companyName(business), years)
                : resolvePhrase(business);
        byte[] card = greetingCard(business, employee, kind, name, phrase, years, role);
        String who = employee == null ? "colaborador" : firstName(employee);
        String subject = ("anniversary".equals(kind)
                ? "Aniversario de servicio, " + who
                : "¡Feliz cumpleaños, " + who + "!") + " (prueba)";
        String html = card.length > 0 ? cardHtml(companyName(business), phrase) : buildHtml(business, name, phrase);
        boolean ok = sendGreeting(new LinkedHashSet<>(List.of(toEmail.trim())), subject, html, card);
        String worker = employee != null && isEmail(employee.getEmail()) ? employee.getEmail().trim() : "sin correo en su ficha";
        List<String> notices = noticeEmails(businessId);
        String company = notices.isEmpty() ? "sin correos en Avisos de caducidad" : String.join(", ", notices);
        if (!ok) {
            res.setFailed(1);
            String why = emailService.lastFailure();
            res.setMessage(why == null || why.isBlank() ? "No se pudo enviar la prueba." : why);
            return res;
        }
        res.setSent(1);
        res.setMessage("Prueba enviada a " + toEmail.trim()
                + ". El día real irá al trabajador (" + worker + ") y a la empresa (" + company + ").");
        return res;
    }

    @Transactional
    public void updateEmployeeEmail(Long businessId, Long employeeId, String email) {
        if (!isEmail(email)) {
            throw new IllegalArgumentException("El correo del trabajador no es válido.");
        }
        BusinessEmployee employee = employeeRepository.findById(employeeId)
                .filter(item -> item.getBusiness() != null && businessId.equals(item.getBusiness().getId()))
                .orElseThrow(() -> new IllegalArgumentException("Trabajador no encontrado en esta empresa."));
        employee.setEmail(email.trim());
        employeeRepository.save(employee);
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
        if (employee != null && isEmail(employee.getEmail())) to.add(employee.getEmail().trim());
        to.addAll(noticeEmails(business.getId()));
        return to;
    }

    /** Correos registrados en Avisos de caducidad. Ahí se arma la lista de la empresa. */
    private List<String> noticeEmails(Long businessId) {
        try {
            List<String> emails = expiryNotificationService.getConfig(businessId).getEmails();
            if (emails == null) return List.of();
            List<String> clean = new ArrayList<>();
            for (String email : emails) {
                if (isEmail(email) && !clean.contains(email.trim())) clean.add(email.trim());
            }
            return clean;
        } catch (Exception e) {
            return List.of();
        }
    }

    public static final class CardView {
        public final byte[] png;
        public final boolean hasPerson;
        public final boolean borrowed;
        public final String workerEmail;
        public final String companyEmail;
        public final String subject;
        public final String personName;

        public CardView(byte[] png, boolean hasPerson, boolean borrowed, String workerEmail, String companyEmail, String subject, String personName) {
            this.png = png;
            this.hasPerson = hasPerson;
            this.borrowed = borrowed;
            this.workerEmail = workerEmail == null ? "" : workerEmail;
            this.companyEmail = companyEmail == null ? "" : companyEmail;
            this.subject = subject == null ? "" : subject;
            this.personName = personName == null ? "" : personName;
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
        BusinessEmployee employee = pickPreviewEmployee(businessId, employeeId, kind);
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
        boolean hasPerson = "anniversary".equals(kind)
                ? employee != null && employee.getFechaIngreso() != null
                : employee != null && employee.getDateBirth() != null;
        String subject = "anniversary".equals(kind)
                ? "Aniversario de servicio, " + (employee == null ? "colaborador" : firstName(employee))
                : "¡Feliz cumpleaños, " + (employee == null ? "colaborador" : firstName(employee)) + "!";
        String worker = employee != null && isEmail(employee.getEmail()) ? employee.getEmail().trim() : "";
        String company = String.join(", ", noticeEmails(businessId));
        return new CardView(png, hasPerson, employee != null && !own, worker, company, subject, name);
    }

    private BusinessEmployee pickPreviewEmployee(Long businessId, Long employeeId, String kind) {
        if (employeeId != null) {
            return employeeRepository.findById(employeeId)
                    .filter(employee -> employee.getBusiness() != null && businessId.equals(employee.getBusiness().getId()))
                    .orElse(null);
        }
        if ("anniversary".equals(kind)) {
            BusinessEmployee own = soonestAnniversary(employeeRepository.findByBusinessId(businessId));
            if (own != null) return own;
            return soonestAnniversary(employeeRepository.findAll());
        }
        BusinessEmployee own = soonestBirthday(employeeRepository.findByBusinessId(businessId));
        if (own != null) return own;
        return soonestBirthday(employeeRepository.findAll());
    }

    /** Deja las próximas fechas. Si varias personas caen en una de esas fechas, se quedan todas. */
    private List<BirthdayUpcomingItemDto> keepNextDates(List<BirthdayUpcomingItemDto> rows, int dates) {
        List<Integer> chosen = new ArrayList<>();
        for (BirthdayUpcomingItemDto row : rows) {
            if (!chosen.contains(row.getDaysLeft())) chosen.add(row.getDaysLeft());
            if (chosen.size() == dates) break;
        }
        List<BirthdayUpcomingItemDto> kept = new ArrayList<>();
        for (BirthdayUpcomingItemDto row : rows) {
            if (chosen.contains(row.getDaysLeft())) kept.add(row);
        }
        return kept;
    }

    /** Aniversario más cercano, aunque falten más de 10 días. */
    private BusinessEmployee soonestAnniversary(List<BusinessEmployee> people) {
        LocalDate today = today();
        BusinessEmployee soonest = null;
        long best = Long.MAX_VALUE;
        for (BusinessEmployee employee : people) {
            if (Boolean.FALSE.equals(employee.getActive())) continue;
            if (employee.getStatus() != null && "INACTIVO".equalsIgnoreCase(employee.getStatus())) continue;
            if (employee.getFechaIngreso() == null) continue;
            LocalDate next = nextBirthday(employee.getFechaIngreso(), today);
            if (next == null) continue;
            if (Period.between(employee.getFechaIngreso(), next).getYears() < 1) continue;
            long days = ChronoUnit.DAYS.between(today, next);
            if (days < best) {
                best = days;
                soonest = employee;
            }
        }
        return soonest;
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
        LocalDate next = nextBirthday(employee.getFechaIngreso(), today());
        int n = Period.between(employee.getFechaIngreso(), next == null ? today() : next).getYears();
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
        LocalDate next = nextBirthday(employee.getFechaIngreso(), today());
        int years = Period.between(employee.getFechaIngreso(), next == null ? today() : next).getYears();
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
        if ("anniversary".equals(kind) && (placement == null || !placement.contains("\"name\""))) {
            placement = DEFAULT_ANNIVERSARY;
        }
        boolean hasFile = slot != null || greetingCardService.filePath(business.getId(), kind) != null;
        if ((placement == null || placement.isBlank()) && !hasFile) {
            return new byte[0];
        }
        Map<String, String> values = new LinkedHashMap<>();
        values.put("#kind", kind);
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
