package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvEducation;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvExperience;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvLanguage;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvResponse;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Mise en page du CV en PDF (ALUM-197, ALUM-272). Le PDF tient toujours sur une page A4 : la typographie est
 * réduite, puis les marges ; un CV encore trop long est coupé en bas de page ({@link Result#onePage()} faux).
 *
 * <ul>
 *   <li>Modèles français (MODERN_BLUE, UASZ_VERT, CLASSIC) : deux colonnes, photo ou initiales, informations
 *       personnelles facultatives (âge, nationalité, permis), formation puis expériences, centres d'intérêt.</li>
 *   <li>Modèles anglais (RESUME_CLASSIC, RESUME_MODERN) : une colonne, ni photo ni informations personnelles,
 *       Professional Summary, expériences en puces, dates au format anglais (« Sep 2024 – Present »).</li>
 * </ul>
 * Les polices PDF standard ne couvrent que le jeu WinAnsi : les autres caractères (emojis, par exemple) sont retirés.
 */
@Component
public class CvPdfRenderer {

    static final String ENGLISH = "Anglais";
    private static final float MM = 72f / 25.4f;
    private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
    private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    private static final float SIDEBAR = 64 * MM;
    private static final float LINE_SPACING = 1.3f;
    /** Réglages essayés dans l'ordre (échelle de la typographie, marge en mm) : la typographie d'abord. */
    private static final float[][] FITS = {
        {1f, 8}, {0.94f, 8}, {0.88f, 8}, {0.82f, 8}, {0.82f, 6}, {0.76f, 6}, {0.76f, 4.5f}, {0.7f, 4.5f}};
    /** Téléphone fictif pour mesurer la place du vrai, sans appeler user-service. */
    static final String PHONE_PLACEHOLDER = "+221 00 000 00 00";

    private static final Color INK = new Color(0x14231B);
    private static final Color MUTED = new Color(0x5B6B62);
    private static final Color LIGHT = new Color(0xF3F8F5);
    private static final Color BLUE = new Color(0x1D4F91);

    private final Clock clock;

    @Autowired
    public CvPdfRenderer() {
        this(Clock.systemDefaultZone());
    }

    /** Horloge fixée par les tests (âge affiché sur le CV). */
    CvPdfRenderer(Clock clock) {
        this.clock = clock;
    }

    /** Le PDF, et s'il tient sur une page sans rien couper. */
    public record Result(byte[] content, boolean onePage) {

        @Override
        public boolean equals(Object other) {
            return other instanceof Result that && onePage == that.onePage && Arrays.equals(content, that.content);
        }

        @Override
        public int hashCode() {
            return 31 * Arrays.hashCode(content) + Boolean.hashCode(onePage);
        }

        @Override
        public String toString() {
            return "Result[content=" + content.length + " octets, onePage=" + onePage + "]";
        }
    }

    /** Modèles des deux langues ; un code inconnu retombe sur le premier modèle de la langue. */
    enum Template {
        MODERN_BLUE(BLUE, true, false, false),
        UASZ_VERT(new Color(0x0B5D3B), true, false, false),
        CLASSIC(INK, false, true, false),
        RESUME_CLASSIC(INK, false, true, true),
        RESUME_MODERN(BLUE, false, false, true);

        private final Color accent;
        private final boolean filledSidebar;
        private final boolean serif;
        private final boolean english;

        Template(Color accent, boolean filledSidebar, boolean serif, boolean english) {
            this.accent = accent;
            this.filledSidebar = filledSidebar;
            this.serif = serif;
            this.english = english;
        }

        static Template of(String code, boolean english) {
            for (Template template : values()) {
                if (template.name().equals(code) && template.english == english) {
                    return template;
                }
            }
            return english ? RESUME_CLASSIC : MODERN_BLUE;
        }
    }

    /** Côté maximal accepté pour l'image d'origine : au-delà, la photo est ignorée (image piégée). */
    static final int MAX_SOURCE_SIDE = 12_000;
    /** Côté visé pour la photo imprimée (cercle de 26 mm) : largement suffisant en 300 dpi. */
    static final int PHOTO_SIDE = 400;

    /**
     * @param phone téléphone à afficher, ou {@code null}
     * @param photo photo du CV (JPEG ou PNG), ou {@code null} : les initiales la remplacent. Jamais dans un CV anglais.
     */
    public Result render(CvResponse cv, StudentProfileEntity student, String phone, byte[] photo) {
        boolean english = ENGLISH.equals(cv.getLanguage());
        Template template = Template.of(cv.getTemplate(), english);
        // La photo prend exactement la place des initiales : la mise en page se cherche sans elle,
        // puis la photo n'est décodée qu'une fois, réduite, pour la version retenue.
        float[] chosen = FITS[FITS.length - 1];
        boolean onePage = false;
        byte[] content = null;
        for (float[] fit : FITS) {
            Attempt attempt = new Attempt(template, fit[0], fit[1] * MM, today());
            content = attempt.draw(cv, student, phone, null);
            if (!attempt.overflow) {
                chosen = fit;
                onePage = true;
                break;
            }
        }
        BufferedImage portrait = english || photo == null ? null : thumbnail(photo);
        if (portrait != null) {
            content = new Attempt(template, chosen[0], chosen[1] * MM, today()).draw(cv, student, phone, portrait);
        }
        return new Result(content, onePage);
    }

    /**
     * Photo réduite à {@link #PHOTO_SIDE} pixels environ, décodée par sous-échantillonnage : la mémoire utilisée
     * dépend de la taille réduite, pas de celle annoncée par le fichier. {@code null} si l'image est illisible
     * ou démesurée (plus de {@link #MAX_SOURCE_SIDE} pixels de côté) : les initiales la remplacent.
     */
    static BufferedImage thumbnail(byte[] data) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > MAX_SOURCE_SIDE || height > MAX_SOURCE_SIDE) {
                    return null;
                }
                int step = Math.max(1, Math.max(width, height) / PHOTO_SIDE);
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, param);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Vrai si le CV tient sur une page (la photo prend la place des initiales : elle ne change rien). */
    public boolean fitsOnePage(CvResponse cv, StudentProfileEntity student, boolean withPhone) {
        return render(cv, student, withPhone ? PHONE_PLACEHOLDER : null, null).onePage();
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    /** Position d'écriture dans une colonne de la page. */
    private static final class Column {
        private final float x;
        private final float width;
        private float y;

        private Column(float x, float width, float y) {
            this.x = x;
            this.width = width;
            this.y = y;
        }
    }

    /** Un essai de mise en page, à une échelle et une marge données. */
    private static final class Attempt {
        private final Template template;
        private final float scale;
        private final float margin;
        private final LocalDate today;
        private final PDFont regular;
        private final PDFont bold;
        private final PDFont italic;
        private PDDocument document;
        private PDPageContentStream stream;
        private boolean overflow;

        private Attempt(Template template, float scale, float margin, LocalDate today) {
            this.template = template;
            this.scale = scale;
            this.margin = margin;
            this.today = today;
            this.regular = new PDType1Font(template.serif ? FontName.TIMES_ROMAN : FontName.HELVETICA);
            this.bold = new PDType1Font(template.serif ? FontName.TIMES_BOLD : FontName.HELVETICA_BOLD);
            this.italic = new PDType1Font(template.serif ? FontName.TIMES_ITALIC : FontName.HELVETICA_OBLIQUE);
        }

        private byte[] draw(CvResponse cv, StudentProfileEntity student, String phone, BufferedImage photo) {
            try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                document = doc;
                PDPage page = new PDPage(PDRectangle.A4);
                doc.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(doc, page)) {
                    stream = content;
                    if (template.english) {
                        english(cv, student, phone);
                    } else {
                        french(cv, student, phone, photo);
                    }
                }
                doc.save(out);
                return out.toByteArray();
            } catch (IOException e) {
                throw new UncheckedIOException("Impossible de générer le PDF du CV", e);
            }
        }

        // ---------- CV français : deux colonnes ----------

        private void french(CvResponse cv, StudentProfileEntity student, String phone, BufferedImage photo)
                throws IOException {
            stream.setNonStrokingColor(template.filledSidebar ? template.accent : LIGHT);
            stream.addRect(0, 0, SIDEBAR, PAGE_HEIGHT);
            stream.fill();

            Column main = new Column(SIDEBAR + margin, PAGE_WIDTH - SIDEBAR - 2 * margin, PAGE_HEIGHT - margin);
            write(main, fullName(student), bold, 22, template.accent);
            write(main, cv.getTitle(), italic, 12, MUTED);
            if (hasText(cv.getSummary())) {
                heading(main, "Profil", template.accent, false);
                write(main, cv.getSummary(), regular, 10, INK);
            }
            if (!cv.getEducations().isEmpty()) {
                heading(main, "Formation", template.accent, false);
                for (CvEducation e : cv.getEducations()) {
                    write(main, join(" - ", e.getDegree(), e.getFieldOfStudy()), bold, 11, INK);
                    write(main, e.getInstitution(), regular, 10, INK);
                    write(main, period(e.getStartDate(), e.getEndDate(), false), italic, 9, template.accent);
                    gap(main, 5);
                }
            }
            if (!cv.getExperiences().isEmpty()) {
                heading(main, "Expériences professionnelles", template.accent, false);
                for (CvExperience e : cv.getExperiences()) {
                    write(main, join(" - ", e.getPosition(), e.getCompanyName()), bold, 11, INK);
                    write(main, period(e.getStartDate(), e.getEndDate(), false), italic, 9, template.accent);
                    write(main, e.getDescription(), regular, 10, INK);
                    gap(main, 5);
                }
            }

            Color text = template.filledSidebar ? Color.WHITE : INK;
            Column side = new Column(margin, SIDEBAR - 2 * margin, PAGE_HEIGHT - margin);
            portrait(side, student, photo, text);
            heading(side, "Contact", text, false);
            write(side, student.getEmail(), regular, 9, text);
            write(side, phone, regular, 9, text);
            List<String> personal = personal(cv);
            if (!personal.isEmpty()) {
                heading(side, "Informations", text, false);
                for (String line : personal) {
                    write(side, line, regular, 9, text);
                }
            }
            if (!cv.getSkills().isEmpty()) {
                heading(side, "Compétences", text, false);
                for (String skill : cv.getSkills()) {
                    write(side, "• " + skill, regular, 9, text);
                }
            }
            if (!cv.getLanguages().isEmpty()) {
                heading(side, "Langues", text, false);
                for (CvLanguage language : cv.getLanguages()) {
                    write(side, join(" : ", language.getLanguage(), language.getProficiency()), regular, 9, text);
                }
            }
            if (!student.getInterests().isEmpty()) {
                heading(side, "Centres d’intérêt", text, false);
                for (String interest : student.getInterests()) {
                    write(side, "• " + interest, regular, 9, text);
                }
            }
        }

        /** Âge (pas la date de naissance), nationalité et permis : CV français seulement. */
        private List<String> personal(CvResponse cv) {
            List<String> lines = new ArrayList<>();
            if (cv.getBirthDate() != null && !cv.getBirthDate().isAfter(today)) {
                lines.add(Period.between(cv.getBirthDate(), today).getYears() + " ans");
            }
            if (hasText(cv.getNationality())) {
                lines.add("Nationalité : " + cv.getNationality());
            }
            if (hasText(cv.getDrivingLicence())) {
                lines.add(cv.getDrivingLicence());
            }
            return lines;
        }

        /** Photo découpée en cercle, ou initiales sur un disque. */
        private void portrait(Column side, StudentProfileEntity student, BufferedImage photo, Color text) throws IOException {
            float radius = 13 * MM * scale;
            float cx = SIDEBAR / 2;
            float cy = side.y - radius;
            if (photo != null) {
                PDImageXObject image = LosslessFactory.createFromImage(document, photo);
                stream.saveGraphicsState();
                circle(cx, cy, radius);
                stream.clip();
                stream.drawImage(image, cx - radius, cy - radius, 2 * radius, 2 * radius);
                stream.restoreGraphicsState();
            } else {
                stream.setNonStrokingColor(template.filledSidebar ? Color.WHITE : template.accent);
                circle(cx, cy, radius);
                stream.fill();
                String initials = initials(student, bold);
                float size = 20 * scale;
                float width = bold.getStringWidth(initials) / 1000 * size;
                stream.beginText();
                stream.setFont(bold, size);
                stream.setNonStrokingColor(template.filledSidebar ? template.accent : Color.WHITE);
                stream.newLineAtOffset(cx - width / 2, cy - size * 0.35f);
                stream.showText(initials);
                stream.endText();
            }
            side.y = cy - radius - 4 * MM * scale;
            stream.setNonStrokingColor(text);
        }

        private void circle(float cx, float cy, float r) throws IOException {
            float k = 0.552284749831f * r;
            stream.moveTo(cx + r, cy);
            stream.curveTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r);
            stream.curveTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy);
            stream.curveTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r);
            stream.curveTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy);
            stream.closePath();
        }

        // ---------- CV anglais : une colonne ----------

        private void english(CvResponse cv, StudentProfileEntity student, String phone) throws IOException {
            Column page = new Column(margin + 4 * MM, PAGE_WIDTH - 2 * (margin + 4 * MM), PAGE_HEIGHT - margin);
            write(page, fullName(student), bold, 22, template.accent);
            write(page, cv.getTitle(), italic, 12, MUTED);
            write(page, join("  |  ", student.getEmail(), phone), regular, 9.5f, INK);
            if (hasText(cv.getSummary())) {
                heading(page, "Professional Summary", template.accent, true);
                write(page, cv.getSummary(), regular, 10, INK);
            }
            if (!cv.getExperiences().isEmpty()) {
                heading(page, "Experience", template.accent, true);
                for (CvExperience e : cv.getExperiences()) {
                    titleWithDates(page, join(", ", e.getPosition(), e.getCompanyName()),
                            period(e.getStartDate(), e.getEndDate(), true));
                    for (String achievement : bullets(e.getDescription())) {
                        write(page, "• " + achievement, regular, 10, INK);
                    }
                    gap(page, 5);
                }
            }
            if (!cv.getEducations().isEmpty()) {
                heading(page, "Education", template.accent, true);
                for (CvEducation e : cv.getEducations()) {
                    titleWithDates(page, join(", ", e.getDegree(), e.getFieldOfStudy()),
                            period(e.getStartDate(), e.getEndDate(), true));
                    write(page, e.getInstitution(), regular, 10, INK);
                    gap(page, 5);
                }
            }
            if (!cv.getSkills().isEmpty()) {
                heading(page, "Skills", template.accent, true);
                write(page, String.join(", ", cv.getSkills()), regular, 10, INK);
            }
            if (!cv.getLanguages().isEmpty()) {
                heading(page, "Languages", template.accent, true);
                write(page, cv.getLanguages().stream()
                        .map(l -> hasText(l.getProficiency()) ? l.getLanguage() + " (" + l.getProficiency() + ")"
                                : l.getLanguage())
                        .collect(Collectors.joining(", ")), regular, 10, INK);
            }
        }

        /** Intitulé en gras à gauche, dates en italique alignées à droite sur la même ligne. */
        private void titleWithDates(Column column, String title, String dates) throws IOException {
            float size = 11 * scale;
            String right = printable(dates, italic);
            float rightWidth = right.isEmpty() ? 0 : italic.getStringWidth(right) / 1000 * 9 * scale;
            List<String> lines = wrap(printable(title, bold), bold, size, column.width - rightWidth - 8);
            if (lines.isEmpty()) {
                lines = List.of("");
            }
            for (int i = 0; i < lines.size(); i++) {
                if (!room(column, size * LINE_SPACING)) {
                    return;
                }
                column.y -= size * LINE_SPACING;
                text(lines.get(i), bold, size, INK, column.x, column.y);
                if (i == 0 && !right.isEmpty()) {
                    text(right, italic, 9 * scale, template.accent, column.x + column.width - rightWidth, column.y);
                }
            }
        }

        // ---------- écriture ----------

        private void heading(Column column, String title, Color color, boolean rule) throws IOException {
            gap(column, 9);
            // le titre ne reste pas seul en bas de page
            if (!room(column, 3 * 11 * scale * LINE_SPACING)) {
                return;
            }
            write(column, title.toUpperCase(Locale.FRENCH), bold, 11, color);
            if (rule) {
                stream.setStrokingColor(color);
                stream.setLineWidth(0.6f);
                stream.moveTo(column.x, column.y - 2.5f * scale);
                stream.lineTo(column.x + column.width, column.y - 2.5f * scale);
                stream.stroke();
            }
            gap(column, 4);
        }

        /** Écrit un texte avec retour à la ligne ; ce qui ne tient plus sur la page est coupé et signalé. */
        private void write(Column column, String value, PDFont font, float size, Color color) throws IOException {
            if (!hasText(value)) {
                return;
            }
            float scaled = size * scale;
            for (String paragraph : value.split("\\R")) {
                for (String line : wrap(printable(paragraph, font), font, scaled, column.width)) {
                    if (!room(column, scaled * LINE_SPACING)) {
                        return;
                    }
                    column.y -= scaled * LINE_SPACING;
                    text(line, font, scaled, color, column.x, column.y);
                }
            }
        }

        private boolean room(Column column, float height) {
            if (column.y - height < margin) {
                overflow = true;
                return false;
            }
            return true;
        }

        private void gap(Column column, float points) {
            column.y -= points * scale;
        }

        private void text(String line, PDFont font, float size, Color color, float x, float y) throws IOException {
            stream.beginText();
            stream.setFont(font, size);
            stream.setNonStrokingColor(color);
            stream.newLineAtOffset(x, y);
            stream.showText(line);
            stream.endText();
        }

        private String period(LocalDate start, LocalDate end, boolean english) {
            return CvPdfRenderer.period(start, end, english);
        }
    }

    // ---------- utilitaires ----------

    static String fullName(StudentProfileEntity student) {
        return join(" ", student.getFirstName(), student.getLastName());
    }

    /** Première lettre du prénom et du nom que la police sait écrire (« Ŋdiaye » n'en donne aucune). */
    static String initials(StudentProfileEntity student, PDFont font) {
        StringBuilder initials = new StringBuilder();
        for (String part : new String[] {student.getFirstName(), student.getLastName()}) {
            if (part != null) {
                part.codePoints().filter(Character::isLetter)
                        .mapToObj(c -> printable(Character.toString(c).toUpperCase(Locale.FRENCH), font))
                        .filter(letter -> !letter.isEmpty())
                        .findFirst()
                        .ifPresent(initials::append);
            }
        }
        return initials.isEmpty() ? "CV" : initials.toString();
    }

    /** Une réalisation par ligne ; les puces saisies à la main (-, *, •) sont retirées. */
    static List<String> bullets(String description) {
        if (!hasText(description)) {
            return List.of();
        }
        return description.lines()
                .map(line -> line.strip().replaceFirst("^[-*•]\\s*", ""))
                .filter(line -> !line.isEmpty())
                .toList();
    }

    static List<String> wrap(String text, PDFont font, float size, float width) throws IOException {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        if (text.isBlank()) {
            return lines;
        }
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

    static String printable(String text, PDFont font) {
        if (text == null) {
            return "";
        }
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

    static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    static String join(String separator, String first, String second) {
        if (!hasText(first)) {
            return hasText(second) ? second : "";
        }
        return hasText(second) ? first + separator + second : first;
    }

    /** « sept. 2024 – Aujourd’hui » en français, « Sep 2024 – Present » en anglais. */
    static String period(LocalDate start, LocalDate end, boolean english) {
        if (start == null && end == null) {
            return "";
        }
        DateTimeFormatter format = DateTimeFormatter.ofPattern("MMM yyyy", english ? Locale.US : Locale.FRANCE);
        String from = start == null ? "…" : start.format(format);
        String to = end == null ? (english ? "Present" : "Aujourd’hui") : end.format(format);
        return from + " – " + to;
    }
}
