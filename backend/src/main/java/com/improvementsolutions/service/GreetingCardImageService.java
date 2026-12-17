package com.improvementsolutions.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class GreetingCardImageService {

    /** A4 horizontal, el doble del lienzo del diseñador (820×580 aprox.). */
    private static final int WIDTH = 1684;
    private static final int HEIGHT = 1191;
    private static final Map<String, Font> FACES = new HashMap<>();

    static {
        loadFace("greatvibes", "/fonts/GreatVibes-Regular.ttf");
        loadFace("pacifico", "/fonts/Pacifico-Regular.ttf");
        loadFace("poppins", "/fonts/Poppins-Regular.ttf");
        loadFace("poppinsbold", "/fonts/Poppins-Bold.ttf");
    }

    private final ObjectMapper objectMapper;

    public byte[] render(String placementJson, Resource background, Map<String, String> values) {
        return render(placementJson, background, values, null, null);
    }

    public byte[] render(String placementJson, Resource background, Map<String, String> values, BufferedImage person, BufferedImage logo) {
        try {
            BufferedImage canvas = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = canvas.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setColor(new Color(248, 250, 252));
            g.fillRect(0, 0, WIDTH, HEIGHT);
            if (background != null) {
                try (var in = background.getInputStream()) {
                    BufferedImage photo = ImageIO.read(in);
                    if (photo != null) g.drawImage(photo, 0, 0, WIDTH, HEIGHT, null);
                } catch (Exception ignored) {
                    // Sin fondo se queda el lienzo claro.
                }
            }
            JsonNode list = placementJson == null || placementJson.isBlank() ? null : objectMapper.readTree(placementJson);
            boolean hasDate = false;
            if (list != null && list.isArray()) {
                for (JsonNode node : list) {
                    if ("date".equals(text(node, "key")) || looksLikeDateHint(text(node, "sample"))) hasDate = true;
                    drawBox(g, node, values, person, logo);
                }
            }
            String when = values == null ? "" : values.getOrDefault("date", "");
            boolean anniversary = values != null && "anniversary".equals(values.get("#kind"));
            if (!anniversary && !hasDate && when != null && !when.isBlank()) {
                com.fasterxml.jackson.databind.node.ObjectNode date = objectMapper.createObjectNode();
                date.put("key", "date");
                date.put("x", 58);
                date.put("y", 46);
                date.put("w", 32);
                date.put("h", 12);
                date.put("fontSize", 16);
                date.put("bold", true);
                date.put("color", "#ffffff");
                date.put("align", "center");
                date.put("backgroundColor", "#f59e0b");
                date.put("frame", "pill");
                date.put("fontFamily", "Poppins");
                drawBox(g, date, values, person, logo);
            }
            g.dispose();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(canvas, "png", out);
            return out.toByteArray();
        } catch (Exception e) {
            return new byte[0];
        }
    }

    private void drawBox(Graphics2D g, JsonNode node, Map<String, String> values, BufferedImage person, BufferedImage logo) {
        String key = text(node, "key");
        if ("photo".equals(key)) {
            drawMedia(g, node, person, true);
            return;
        }
        if ("logo".equals(key)) {
            drawMedia(g, node, logo, false);
            return;
        }
        if ("role".equals(key) && (values.get("role") == null || values.get("role").isBlank())) return;
        String sample = text(node, "sample");
        String content = values.get(key);
        if (content == null || content.isBlank()) content = sample;
        String when = values.get("date");
        if (when != null && !when.isBlank() && ("date".equals(key) || looksLikeDateHint(sample) || looksLikeDateHint(content))) {
            content = when;
        }
        content = fillBrackets(content, values);
        if (content == null || content.isBlank()) return;
        int x = px(node, "x", WIDTH);
        int y = px(node, "y", HEIGHT);
        int w = Math.max(20, px(node, "w", WIDTH));
        int h = Math.max(16, px(node, "h", HEIGHT));
        String background = text(node, "backgroundColor");
        boolean framed = node.path("framed").asBoolean(false);
        if (background.startsWith("#") && !"transparent".equals(background)) {
            g.setColor(color(background, Color.WHITE));
            g.fill(new RoundRectangle2D.Float(x, y, w, h, radius(node), radius(node)));
        }
        if (framed) {
            g.setColor(color(text(node, "borderColor"), new Color(29, 78, 216)));
            g.setStroke(new BasicStroke(3f));
            g.draw(new RoundRectangle2D.Float(x + 1, y + 1, w - 2, h - 2, radius(node), radius(node)));
        }
        int size = Math.max(12, (int) Math.round(node.path("fontSize").asInt(16) * (HEIGHT / 580d)));
        boolean bold = node.path("bold").asBoolean(false);
        g.setFont(face(text(node, "fontFamily"), bold, size));
        g.setColor(color(text(node, "color"), new Color(15, 23, 42)));
        List<String> lines = wrap(g, content, w - 16);
        FontMetrics metrics = g.getFontMetrics();
        int lineHeight = metrics.getHeight();
        int block = lines.size() * lineHeight;
        int top = y + Math.max(4, (h - block) / 2) + metrics.getAscent();
        String align = text(node, "align");
        for (String line : lines) {
            int textWidth = metrics.stringWidth(line);
            int left = x + 8;
            if ("center".equals(align)) left = x + (w - textWidth) / 2;
            if ("right".equals(align)) left = x + w - textWidth - 8;
            if (top < y + h) g.drawString(line, left, top);
            top += lineHeight;
        }
    }

    private String fillBrackets(String content, Map<String, String> values) {
        if (content == null || content.isBlank() || values == null) return content;
        String anos = blank(values.get("#anos"));
        String numero = blank(values.get("#numero"));
        String empresa = blank(values.get("#empresa"));
        String representante = blank(values.get("#representante"));
        String talento = blank(values.get("#talento"));
        String lugar = blank(values.get("#lugarFecha"));
        String ciudad = blank(values.get("#ciudad"));
        String dia = blank(values.get("#dia"));
        String mes = blank(values.get("#mes"));
        String ano = blank(values.get("#ano"));
        String out = content;
        if (!anos.isBlank()) {
            out = out.replaceAll("(?i)\\[años\\]", anos);
            out = out.replaceAll("(?i)\\[anos\\]", anos);
        }
        if (!numero.isBlank()) out = out.replaceAll("(?i)\\[x\\]", numero);
        if (!empresa.isBlank()) {
            out = out.replaceAll("(?i)\\[nombre de la empresa\\]", empresa);
            out = out.replaceAll("(?i)\\[empresa\\]", empresa);
        }
        if (!representante.isBlank()) {
            out = out.replaceAll("(?i)\\[nombre del representante\\]", representante);
            out = out.replaceAll("(?i)\\[representante legal\\]", representante);
            out = out.replaceAll("(?i)\\[representante\\]", representante);
            out = out.replaceAll("(?i)^nombre\\s*(\\R)\\s*(gerente general)\\s*$", representante + "$1$2");
        }
        if (!talento.isBlank()) {
            out = out.replaceAll("(?i)\\[nombre de talento humano\\]", talento);
            out = out.replaceAll("(?i)\\[talento humano\\]", talento);
            out = out.replaceAll("(?i)^nombre\\s*(\\R)\\s*(talento humano)\\s*$", talento + "$1$2");
        }
        if (!lugar.isBlank()) {
            out = out.replaceAll("(?i)^ciudad,\\s*d[ií]a\\s+de\\s+mes\\s+de\\s+a[nñ]o\\s*$", lugar);
        }
        if (!ciudad.isBlank()) out = out.replaceAll("(?i)\\[ciudad\\]", ciudad);
        if (!dia.isBlank()) out = out.replaceAll("(?i)\\[d[ií]a\\]", dia);
        if (!mes.isBlank()) out = out.replaceAll("(?i)\\[mes\\]", mes);
        if (!ano.isBlank()) out = out.replaceAll("(?i)\\[a[nñ]o\\]", ano);
        return out.replace("..", ".");
    }

    private String blank(String value) {
        return value == null ? "" : value;
    }

    private boolean looksLikeDateHint(String value) {
        if (value == null || value.isBlank()) return false;
        String plain = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase();
        return plain.contains("dia") && plain.contains("mes");
    }

    private void drawMedia(Graphics2D g, JsonNode node, BufferedImage image, boolean cover) {
        if (image == null) return;
        int x = px(node, "x", WIDTH);
        int y = px(node, "y", HEIGHT);
        int w = Math.max(8, px(node, "w", WIDTH));
        int h = Math.max(8, px(node, "h", HEIGHT));
        String shape = text(node, "shape");
        java.awt.Shape clip;
        if ("circle".equals(shape)) {
            int side = Math.min(w, h);
            clip = new Ellipse2D.Float(x + (w - side) / 2f, y + (h - side) / 2f, side, side);
        } else if ("square".equals(shape)) {
            clip = new java.awt.Rectangle(x, y, w, h);
        } else {
            clip = new RoundRectangle2D.Float(x, y, w, h, 28, 28);
        }
        double scale = cover
                ? Math.max(w / (double) image.getWidth(), h / (double) image.getHeight())
                : Math.min(w / (double) image.getWidth(), h / (double) image.getHeight());
        int dw = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int dh = Math.max(1, (int) Math.round(image.getHeight() * scale));
        int dx = x + (w - dw) / 2;
        int dy = y + (h - dh) / 2;
        java.awt.Shape previous = g.getClip();
        g.setClip(clip);
        g.drawImage(image, dx, dy, dw, dh, null);
        g.setClip(previous);
    }

    private List<String> wrap(Graphics2D g, String content, int width) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : content.split("\\R", -1)) {
            if (paragraph.isBlank()) {
                lines.add("");
                continue;
            }
            StringBuilder current = new StringBuilder();
            for (String word : paragraph.split("\\s+")) {
                if (word.isEmpty()) continue;
                String next = current.isEmpty() ? word : current + " " + word;
                if (g.getFontMetrics().stringWidth(next) > width && !current.isEmpty()) {
                    lines.add(current.toString());
                    current = new StringBuilder(word);
                } else {
                    current = new StringBuilder(next);
                }
            }
            if (!current.isEmpty()) lines.add(current.toString());
        }
        if (lines.isEmpty()) lines.add(content);
        return lines;
    }

    private static void loadFace(String key, String path) {
        try (var in = GreetingCardImageService.class.getResourceAsStream(path)) {
            if (in == null) return;
            Font font = Font.createFont(Font.TRUETYPE_FONT, in);
            GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(font);
            FACES.put(key, font);
        } catch (Exception ignored) {
            // Si la fuente no carga, el correo usa una letra del sistema.
        }
    }

    private Font face(String family, boolean bold, int size) {
        String name = family == null ? "" : family.toLowerCase();
        String key = name.contains("great") ? "greatvibes"
                : name.contains("pacifico") ? "pacifico"
                : name.contains("poppins") ? (bold ? "poppinsbold" : "poppins")
                : "";
        Font loaded = FACES.get(key);
        if (loaded != null) return loaded.deriveFont((float) size);
        int style = bold ? Font.BOLD : Font.PLAIN;
        String awt = name.contains("baskerville") || name.contains("playfair") || name.contains("cinzel") ? "Serif" : "SansSerif";
        return new Font(awt, style, size);
    }

    private int px(JsonNode node, String field, int total) {
        return (int) Math.round(node.path(field).asDouble(0) / 100d * total);
    }

    private int radius(JsonNode node) {
        String frame = text(node, "frame");
        if ("pill".equals(frame)) return 80;
        if ("square".equals(frame)) return 0;
        return 24;
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asText("");
    }

    private Color color(String hex, Color fallback) {
        try {
            if (hex != null && hex.matches("#[0-9a-fA-F]{6}")) {
                return Color.decode(hex);
            }
        } catch (Exception ignored) {
            return fallback;
        }
        return fallback;
    }
}
