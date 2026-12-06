package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.repository.StudentProfileRepository;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvEducation;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvExperience;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvResponse;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * PDF du CV (ALUM-197), généré à chaque demande à partir du CV enregistré et selon son modèle.
 * Mêmes droits de lecture que le CV. Les polices PDF standard ne couvrent que le jeu WinAnsi :
 * les autres caractères (emojis, par exemple) sont retirés.
 */
@Service
public class StudentCvPdfService {

    private static final float MM = 72f / 25.4f;
    private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
    private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    private static final float SIDEBAR = 64 * MM;
    private static final float MARGIN = 8 * MM;
    private static final float LINE_SPACING = 1.3f;

    private static final Color INK = new Color(0x14231B);
    private static final Color MUTED = new Color(0x5B6B62);
    private static final Color LIGHT = new Color(0xF3F8F5);

    private final StudentCvService cvService;
    private final StudentProfileRepository students;
    private final UserServiceClient users;

    public StudentCvPdfService(StudentCvService cvService, StudentProfileRepository students, UserServiceClient users) {
        this.cvService = cvService;
        this.students = students;
        this.users = users;
    }

    public record CvPdf(String fileName, ByteArrayResource content) {
    }

    /** Modèles proposés par le front ; un code inconnu retombe sur MODERN_BLUE, comme à l'écran. */
    private enum Template {
        MODERN_BLUE(new Color(0x1D4F91), true, false),
        UASZ_VERT(new Color(0x0B5D3B), true, false),
        CLASSIC(INK, false, true);

        private final Color accent;
        private final boolean filledSidebar;
        private final boolean serif;

        Template(Color accent, boolean filledSidebar, boolean serif) {
            this.accent = accent;
            this.filledSidebar = filledSidebar;
            this.serif = serif;
        }

        static Template of(String code) {
            for (Template template : values()) {
                if (template.name().equals(code)) {
                    return template;
                }
            }
            return MODERN_BLUE;
        }
    }

    @Transactional(readOnly = true)
    public CvPdf generate(UUID id) {
        CvResponse cv = cvService.get(id); // 404 si l'étudiant ou son CV n'existe pas
        StudentProfileEntity student = students.findById(cv.getStudentId()).orElseThrow();
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // téléphone du compte (user-service), comme dans l'aperçu ; absent si le service ne répond pas
            // masqué si l'étudiant l'a choisi : user-service n'est alors pas appelé
            String phone = !Boolean.FALSE.equals(cv.getShowPhone()) ? users.findPhone(student.getUserId()).orElse(null) : null;
            new Renderer(document, Template.of(cv.getTemplate()), phone).render(cv, student);
            document.save(out);
            return new CvPdf(fileName(student), new ByteArrayResource(out.toByteArray()));
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible de générer le PDF du CV", e);
        }
    }

    private static String fileName(StudentProfileEntity student) {
        String name = "CV " + student.getFirstName() + " " + student.getLastName();
        return Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9]+", "_") + ".pdf";
    }

    /** Position d'écriture dans l'une des deux colonnes. */
    private static final class Column {
        private final float x;
        private final float width;
        private int page;
        private float y = PAGE_HEIGHT - MARGIN;

        private Column(float x, float width) {
            this.x = x;
            this.width = width;
        }
    }

    private static final class Renderer {
        private final PDDocument document;
        private final Template template;
        private final PDFont regular;
        private final PDFont bold;
        private final PDFont italic;
        private final List<PDPageContentStream> pages = new ArrayList<>();
        private final Column side = new Column(MARGIN, SIDEBAR - 2 * MARGIN);
        private final Column main = new Column(SIDEBAR + MARGIN, PAGE_WIDTH - SIDEBAR - 2 * MARGIN);
        private final String phone;

        private Renderer(PDDocument document, Template template, String phone) {
            this.document = document;
            this.template = template;
            this.phone = phone;
            this.regular = new PDType1Font(template.serif ? FontName.TIMES_ROMAN : FontName.HELVETICA);
            this.bold = new PDType1Font(template.serif ? FontName.TIMES_BOLD : FontName.HELVETICA_BOLD);
            this.italic = new PDType1Font(template.serif ? FontName.TIMES_ITALIC : FontName.HELVETICA_OBLIQUE);
        }

        private void render(CvResponse cv, StudentProfileEntity student) throws IOException {
            boolean english = "Anglais".equals(cv.getLanguage());
            try {
                addPage();
                renderMain(cv, student, english);
                renderSidebar(cv, student, english);
            } finally {
                for (PDPageContentStream page : pages) {
                    page.close();
                }
            }
        }

        private void renderMain(CvResponse cv, StudentProfileEntity student, boolean english) throws IOException {
            write(main, student.getFirstName() + " " + student.getLastName(), bold, 22, template.accent);
            write(main, cv.getTitle(), italic, 12, MUTED);
            if (hasText(cv.getSummary())) {
                heading(main, english ? "Profile" : "Profil", template.accent);
                write(main, cv.getSummary(), regular, 10, INK);
            }
            if (!cv.getExperiences().isEmpty()) {
                heading(main, english ? "Work experience" : "Expériences professionnelles", template.accent);
                for (CvExperience e : cv.getExperiences()) {
                    write(main, join(" - ", e.getPosition(), e.getCompanyName()), bold, 11, INK);
                    write(main, period(e.getStartDate(), e.getEndDate(), english), italic, 9, template.accent);
                    write(main, e.getDescription(), regular, 10, INK);
                    main.y -= 6;
                }
            }
            if (!cv.getEducations().isEmpty()) {
                heading(main, english ? "Education" : "Formation", template.accent);
                for (CvEducation e : cv.getEducations()) {
                    write(main, join(" - ", e.getDegree(), e.getFieldOfStudy()), bold, 11, INK);
                    write(main, e.getInstitution(), regular, 10, INK);
                    write(main, period(e.getStartDate(), e.getEndDate(), english), italic, 9, template.accent);
                    main.y -= 6;
                }
            }
        }

        private void renderSidebar(CvResponse cv, StudentProfileEntity student, boolean english) throws IOException {
            Color text = template.filledSidebar ? Color.WHITE : INK;
            heading(side, "Contact", text);
            write(side, student.getEmail(), regular, 9, text);
            if (phone != null && !phone.isBlank()) {
                write(side, phone, regular, 9, text);
            }
            if (!cv.getSkills().isEmpty()) {
                heading(side, english ? "Skills" : "Compétences", text);
                for (String skill : cv.getSkills()) {
                    write(side, "• " + skill, regular, 9, text);
                }
            }
            if (!cv.getLanguages().isEmpty()) {
                heading(side, english ? "Languages" : "Langues", text);
                for (var language : cv.getLanguages()) {
                    write(side, join(" : ", language.getLanguage(), language.getProficiency()), regular, 9, text);
                }
            }
            if (!student.getInterests().isEmpty()) {
                heading(side, english ? "Interests" : "Centres d’intérêt", text);
                for (String interest : student.getInterests()) {
                    write(side, "• " + interest, regular, 9, text);
                }
            }
        }

        private void addPage() throws IOException {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            PDPageContentStream stream = new PDPageContentStream(document, page);
            pages.add(stream);
            stream.setNonStrokingColor(template.filledSidebar ? template.accent : LIGHT);
            stream.addRect(0, 0, SIDEBAR, PAGE_HEIGHT);
            stream.fill();
        }

        /** Passe à la page suivante de la colonne (créée au besoin) si la hauteur demandée ne tient plus. */
        private void ensureSpace(Column column, float height) throws IOException {
            if (column.y - height >= MARGIN) {
                return;
            }
            column.page++;
            if (column.page == pages.size()) {
                addPage();
            }
            column.y = PAGE_HEIGHT - MARGIN;
        }

        private void heading(Column column, String title, Color color) throws IOException {
            column.y -= 8;
            ensureSpace(column, 40); // le titre ne reste pas seul en bas de page
            write(column, title.toUpperCase(Locale.FRENCH), bold, 11, color);
            column.y -= 3;
        }

        private void write(Column column, String text, PDFont font, float size, Color color) throws IOException {
            if (!hasText(text)) {
                return;
            }
            for (String paragraph : text.split("\\R")) {
                for (String line : wrap(printable(paragraph, font), font, size, column.width)) {
                    float height = size * LINE_SPACING;
                    ensureSpace(column, height);
                    column.y -= height;
                    PDPageContentStream stream = pages.get(column.page);
                    stream.beginText();
                    stream.setFont(font, size);
                    stream.setNonStrokingColor(color);
                    stream.newLineAtOffset(column.x, column.y);
                    stream.showText(line);
                    stream.endText();
                }
            }
        }

        private static List<String> wrap(String text, PDFont font, float size, float width) throws IOException {
            List<String> lines = new ArrayList<>();
            StringBuilder line = new StringBuilder();
            for (String word : text.trim().split(" +")) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (fits(candidate, font, size, width)) {
                    line.setLength(0);
                    line.append(candidate);
                    continue;
                }
                if (!line.isEmpty()) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                // un mot plus large que la colonne (adresse email, URL) est coupé
                for (char c : word.toCharArray()) {
                    if (!line.isEmpty() && !fits(line.toString() + c, font, size, width)) {
                        lines.add(line.toString());
                        line.setLength(0);
                    }
                    line.append(c);
                }
            }
            if (!line.isEmpty()) {
                lines.add(line.toString());
            }
            return lines;
        }

        private static boolean fits(String text, PDFont font, float size, float width) throws IOException {
            return font.getStringWidth(text) / 1000 * size <= width;
        }

        private static String printable(String text, PDFont font) {
            StringBuilder result = new StringBuilder();
            text.replaceAll("[\\t\\u00A0\\u202F]", " ").codePoints().forEach(codePoint -> {
                String character = Character.toString(codePoint);
                try {
                    font.encode(character);
                    result.append(character);
                } catch (IOException | IllegalArgumentException e) {
                    // caractère absent de la police : ignoré
                }
            });
            return result.toString();
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String join(String separator, String first, String second) {
        if (!hasText(first)) {
            return hasText(second) ? second : "";
        }
        return hasText(second) ? first + separator + second : first;
    }

    private static String period(LocalDate start, LocalDate end, boolean english) {
        if (start == null && end == null) {
            return "";
        }
        DateTimeFormatter format = DateTimeFormatter.ofPattern("MMM yyyy", english ? Locale.UK : Locale.FRANCE);
        String from = start == null ? "…" : start.format(format);
        String to = end == null ? (english ? "Present" : "Aujourd’hui") : end.format(format);
        return from + " – " + to;
    }
}
