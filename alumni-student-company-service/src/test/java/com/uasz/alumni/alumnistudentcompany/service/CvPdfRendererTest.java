package com.uasz.alumni.alumnistudentcompany.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvEducation;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvExperience;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvLanguage;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvResponse;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

/** ALUM-272 : mise en page du CV sur une page, par langue. */
class CvPdfRendererTest {

    private final CvPdfRenderer renderer = new CvPdfRenderer(
            Clock.fixed(LocalDate.of(2026, 12, 8).atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
    private final StudentProfileEntity awa = new StudentProfileEntity(UUID.randomUUID(), "Awa", "Ndiaye", "awa@zig.univ.sn");

    @Test
    void theFrenchCvShowsThePhoto_theAge_andTheInterests() throws Exception {
        awa.setInterests(List.of("Football"));
        CvResponse cv = cv("Français", "UASZ_VERT").birthDate(LocalDate.of(2001, 12, 9))
                .nationality("Sénégalaise").drivingLicence("Permis B");

        CvPdfRenderer.Result result = renderer.render(cv, awa, null, png());

        assertThat(result.onePage()).isTrue();
        try (PDDocument document = Loader.loadPDF(result.content())) {
            PDPage page = document.getPage(0);
            assertThat(page.getResources().getXObjectNames()).isNotEmpty(); // la photo
            assertThat(new PDFTextStripper().getText(document))
                    .contains("24 ans", "Nationalité : Sénégalaise", "Permis B", "Football", "sept. 2024 – Aujourd’hui");
        }
    }

    @Test
    void theEnglishCvNeverShowsThePhoto_norTheInterests() throws Exception {
        awa.setInterests(List.of("Football"));
        CvResponse cv = cv("Anglais", "INCONNU");

        CvPdfRenderer.Result result = renderer.render(cv, awa, "+221 77 000 00 00", png());

        try (PDDocument document = Loader.loadPDF(result.content())) {
            assertThat(document.getPage(0).getResources().getXObjectNames()).isEmpty();
            assertThat(new PDFTextStripper().getText(document))
                    .contains("awa@zig.univ.sn | +221 77 000 00 00", "SKILLS", "Java, Docker", "English (Fluent)")
                    .doesNotContain("Football");
        }
    }

    @Test
    void aVeryLongCvIsShrunkThenCut() throws Exception {
        CvResponse cv = cv("Français", "CLASSIC").summary("Très long résumé. ".repeat(600));

        CvPdfRenderer.Result result = renderer.render(cv, awa, null, null);

        assertThat(result.onePage()).isFalse();
        try (PDDocument document = Loader.loadPDF(result.content())) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
        }
        assertThat(renderer.fitsOnePage(cv("Français", "CLASSIC"), awa, true)).isTrue();
    }

    @Test
    void helpers() throws Exception {
        assertThat(CvPdfRenderer.bullets("- Built APIs\n\n• Led a team\n* Shipped")).containsExactly(
                "Built APIs", "Led a team", "Shipped");
        assertThat(CvPdfRenderer.bullets(" ")).isEmpty();
        PDType1Font bold = new PDType1Font(FontName.HELVETICA_BOLD);
        assertThat(CvPdfRenderer.initials(new StudentProfileEntity(UUID.randomUUID(), "(Awa)", "1", "x"), bold))
                .isEqualTo("A");
        assertThat(CvPdfRenderer.initials(new StudentProfileEntity(UUID.randomUUID(), "", "", "x"), bold))
                .isEqualTo("CV");
        assertThat(CvPdfRenderer.initials(new StudentProfileEntity(UUID.randomUUID(), "Ŋoné", "Ŋom", "x"), bold))
                .isEqualTo("OO");
        assertThat(CvPdfRenderer.initials(new StudentProfileEntity(UUID.randomUUID(), "Ŋ", "Ŋ", "x"), bold))
                .isEqualTo("CV");
        assertThat(CvPdfRenderer.period(null, null, true)).isEmpty();
        assertThat(CvPdfRenderer.period(null, LocalDate.of(2025, 9, 1), true)).isEqualTo("… – Sep 2025");
        assertThat(CvPdfRenderer.join(" - ", null, "b")).isEqualTo("b");
        assertThat(CvPdfRenderer.join(" - ", "a", " ")).isEqualTo("a");
        assertThat(CvPdfRenderer.printable(null, null)).isEmpty();
    }

    @Test
    void thePhotoIsDecodedSmall_andAHugeOrBrokenImageFallsBackToInitials() throws Exception {
        BufferedImage big = CvPdfRenderer.thumbnail(png(1600, 1200));
        assertThat(big).isNotNull();
        assertThat(Math.max(big.getWidth(), big.getHeight())).isLessThanOrEqualTo(CvPdfRenderer.PHOTO_SIDE);

        assertThat(CvPdfRenderer.thumbnail("pas une image".getBytes())).isNull();
        // en-tête PNG qui annonce 20 000 x 20 000 pixels : refusé sans décoder l'image
        byte[] bomb = png(8, 8);
        java.nio.ByteBuffer.wrap(bomb, 16, 8).putInt(20_000).putInt(20_000);
        assertThat(CvPdfRenderer.thumbnail(bomb)).isNull();

        CvPdfRenderer.Result result = renderer.render(cv("Français", "MODERN_BLUE"), awa, null, bomb);
        try (PDDocument document = Loader.loadPDF(result.content())) {
            assertThat(document.getPage(0).getResources().getXObjectNames()).isEmpty();
            assertThat(new PDFTextStripper().getText(document)).contains("AN");
        }
    }

    private static CvResponse cv(String language, String template) {
        return new CvResponse().id(UUID.randomUUID()).title("Développeuse").template(template).language(language)
                .summary("Back-end.")
                .skills(List.of("Java", "Docker"))
                .experiences(List.of(new CvExperience().companyName("Sonatel").position("Stagiaire")
                        .startDate(LocalDate.of(2024, 9, 1)).description("Une-adresse-tres-longue-sans-espace-"
                                .repeat(6))))
                .educations(List.of(new CvEducation().institution("UASZ").degree("Master")
                        .startDate(LocalDate.of(2023, 10, 1)).endDate(LocalDate.of(2025, 7, 1))))
                .languages(List.of(new CvLanguage().language("English").proficiency("Fluent"),
                        new CvLanguage().language("Wolof")));
    }

    private static byte[] png() throws Exception {
        return png(8, 8);
    }

    private static byte[] png(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
