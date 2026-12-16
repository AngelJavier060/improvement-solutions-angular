package com.improvementsolutions.service;

import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.activation.DataHandler;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.util.ByteArrayDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Properties;

@Service
public class EmailService {
    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);

    @Value("${spring.mail.host:smtp.gmail.com}")
    private String host;

    @Value("${spring.mail.port:587}")
    private int port;

    @Value("${spring.mail.username:}")
    private String from;

    @Value("${spring.mail.password:}")
    private String password;

    @Value("${spring.mail.name:Improvement Solutions}")
    private String fromName;

    private volatile String lastFailure = "";

    /**
     * Envía un correo electrónico para restablecer la contraseña
     * @param to Destinatario
     * @param token Token para restablecer la contraseña
     * @param baseUrl URL base de la aplicación frontend
     */
    public void sendPasswordResetEmail(String to, String token, String baseUrl) {
        String resetLink = baseUrl + "/auth/reset-password?token=" + token;
        if (!sendHtml(to, "Restablecimiento de contraseña - Improvement Solutions", createPasswordResetEmailContent(resetLink))) {
            throw new RuntimeException(lastFailure());
        }
    }

    public boolean isConfigured() {
        return from != null && !from.isBlank() && password != null && !password.isBlank() && host != null && !host.isBlank();
    }

    public String lastFailure() {
        return lastFailure == null ? "" : lastFailure;
    }

    public boolean sendCard(String to, String subject, String htmlContent, byte[] png) {
        if (png == null || png.length == 0) return sendHtml(to, subject, htmlContent);
        lastFailure = "";
        if (!isConfigured()) {
            lastFailure = "Falta SMTP_USERNAME o SMTP_PASSWORD en el archivo .env del servidor.";
            return false;
        }
        try {
            deliverCard(to, subject, htmlContent, png, port, port == 465);
            return true;
        } catch (Exception first) {
            if (port != 465) {
                try {
                    deliverCard(to, subject, htmlContent, png, 465, true);
                    return true;
                } catch (Exception second) {
                    lastFailure = explain(second);
                    return false;
                }
            }
            lastFailure = explain(first);
            return false;
        }
    }

    public boolean sendHtml(String to, String subject, String htmlContent) {
        lastFailure = "";
        if (!isConfigured()) {
            lastFailure = "Falta SMTP_USERNAME o SMTP_PASSWORD en el archivo .env del servidor.";
            logger.warn(lastFailure);
            return false;
        }
        try {
            deliver(to, subject, htmlContent, port, port == 465);
            logger.info("Correo enviado a {} vía {}:{}", to, host, port);
            return true;
        } catch (Exception first) {
            boolean auth = isAuthFailure(first);
            if (!auth && port != 465) {
                try {
                    deliver(to, subject, htmlContent, 465, true);
                    logger.info("Correo enviado a {} vía {}:465", to, host);
                    return true;
                } catch (Exception second) {
                    lastFailure = explain(second);
                    logger.error("Error al enviar correo a {}: {}", to, lastFailure);
                    return false;
                }
            }
            lastFailure = explain(first);
            logger.error("Error al enviar correo a {}: {}", to, lastFailure);
            return false;
        }
    }

    private void deliver(String to, String subject, String html, int usePort, boolean ssl) throws Exception {
        Properties props = new Properties();
        props.put("mail.smtp.host", host);
        props.put("mail.smtp.port", String.valueOf(usePort));
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.ssl.trust", host);
        props.put("mail.smtp.connectiontimeout", "20000");
        props.put("mail.smtp.timeout", "20000");
        props.put("mail.smtp.writetimeout", "20000");
        if (ssl) {
            props.put("mail.smtp.ssl.enable", "true");
            props.put("mail.smtp.socketFactory.port", String.valueOf(usePort));
            props.put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory");
        } else {
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
        }
        Session session = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(from, password);
            }
        });
        MimeMessage message = new MimeMessage(session);
        message.setFrom(new InternetAddress(from, fromName, "UTF-8"));
        message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(to, false));
        message.setSubject(subject, "UTF-8");
        message.setContent(html, "text/html; charset=UTF-8");
        Transport.send(message);
    }

    private void deliverCard(String to, String subject, String html, byte[] png, int usePort, boolean ssl) throws Exception {
        Properties props = new Properties();
        props.put("mail.smtp.host", host);
        props.put("mail.smtp.port", String.valueOf(usePort));
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.ssl.trust", host);
        props.put("mail.smtp.connectiontimeout", "20000");
        props.put("mail.smtp.timeout", "20000");
        props.put("mail.smtp.writetimeout", "20000");
        if (ssl) {
            props.put("mail.smtp.ssl.enable", "true");
            props.put("mail.smtp.socketFactory.port", String.valueOf(usePort));
            props.put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory");
        } else {
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
        }
        Session session = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(from, password);
            }
        });
        MimeMessage message = new MimeMessage(session);
        message.setFrom(new InternetAddress(from, fromName, "UTF-8"));
        message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(to, false));
        message.setSubject(subject, "UTF-8");
        MimeBodyPart htmlPart = new MimeBodyPart();
        htmlPart.setContent(html, "text/html; charset=UTF-8");
        MimeBodyPart imagePart = new MimeBodyPart();
        imagePart.setDataHandler(new DataHandler(new ByteArrayDataSource(png, "image/png")));
        imagePart.setHeader("Content-ID", "<greeting-card>");
        imagePart.setDisposition(MimeBodyPart.INLINE);
        MimeMultipart related = new MimeMultipart("related");
        related.addBodyPart(htmlPart);
        related.addBodyPart(imagePart);
        message.setContent(related);
        Transport.send(message);
    }

    private boolean isAuthFailure(Exception e) {
        String text = String.valueOf(e.getMessage()).toLowerCase();
        return text.contains("authentication") || text.contains("535") || text.contains("username and password");
    }

    private String explain(Exception e) {
        String raw = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (password != null && !password.isBlank()) {
            raw = raw.replace(password, "***");
        }
        String low = raw.toLowerCase();
        if (low.contains("authentication") || low.contains("535") || low.contains("username and password")) {
            return "Gmail rechazó la clave de " + from + ". La contraseña de entrar al correo no sirve para enviar. "
                    + "Crea una contraseña de aplicación en la cuenta de Google y ponla en SMTP_PASSWORD del archivo .env del servidor.";
        }
        if (low.contains("timeout") || low.contains("connect") || low.contains("couldn't connect")) {
            return "El servidor no pudo conectar con " + host + ". Se intentó el puerto " + port + " y el 465.";
        }
        if (raw.length() > 240) raw = raw.substring(0, 240);
        return raw;
    }
    
    /**
     * Crea el contenido HTML del correo de restablecimiento de contraseña
     */
    private String createPasswordResetEmailContent(String resetLink) {
        StringBuilder builder = new StringBuilder();
        
        builder.append("<!DOCTYPE html>");
        builder.append("<html>");
        builder.append("<head>");
        builder.append("<style>");
        builder.append("body { font-family: Arial, sans-serif; line-height: 1.6; }");
        builder.append(".container { max-width: 600px; margin: 0 auto; padding: 20px; }");
        builder.append("h1 { color: #333366; }");
        builder.append(".button { display: inline-block; background-color: #4CAF50; color: white; padding: 10px 20px; text-decoration: none; border-radius: 5px; }");
        builder.append(".footer { margin-top: 30px; font-size: 12px; color: #666; }");
        builder.append("</style>");
        builder.append("</head>");
        builder.append("<body>");
        builder.append("<div class='container'>");
        builder.append("<h1>Restablecimiento de Contraseña</h1>");
        builder.append("<p>Hemos recibido una solicitud para restablecer tu contraseña en Improvement Solutions.</p>");
        builder.append("<p>Para establecer una nueva contraseña, haz clic en el siguiente enlace:</p>");
        builder.append("<p><a class='button' href='").append(resetLink).append("'>Restablecer mi contraseña</a></p>");
        builder.append("<p>Este enlace es válido por 24 horas.</p>");
        builder.append("<p>Si no solicitaste un restablecimiento de contraseña, puedes ignorar este correo.</p>");
        builder.append("<div class='footer'>");
        builder.append("<p>Atentamente,<br>El equipo de Improvement Solutions</p>");
        builder.append("</div>");
        builder.append("</div>");
        builder.append("</body>");
        builder.append("</html>");
        
        return builder.toString();
    }
}
