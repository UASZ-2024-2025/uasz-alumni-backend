package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.model.StudentCvPhotoEntity;
import com.uasz.alumni.alumnistudentcompany.model.StudentProfileEntity;
import com.uasz.alumni.alumnistudentcompany.repository.StudentCvPhotoRepository;
import com.uasz.alumni.alumnistudentcompany.repository.StudentProfileRepository;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvResponse;
import java.text.Normalizer;
import java.util.UUID;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * PDF du CV (ALUM-197), généré à chaque demande à partir de la version enregistrée (française ou anglaise,
 * ALUM-272) et selon son modèle : voir {@link CvPdfRenderer}. Mêmes droits de lecture que le CV.
 */
@Service
public class StudentCvPdfService {

    private final StudentCvService cvService;
    private final StudentProfileRepository students;
    private final StudentCvPhotoRepository photos;
    private final UserServiceClient users;
    private final CvPdfRenderer renderer;

    public StudentCvPdfService(StudentCvService cvService, StudentProfileRepository students,
            StudentCvPhotoRepository photos, UserServiceClient users, CvPdfRenderer renderer) {
        this.cvService = cvService;
        this.students = students;
        this.photos = photos;
        this.users = users;
        this.renderer = renderer;
    }

    public record CvPdf(String fileName, ByteArrayResource content) {
    }

    @Transactional(readOnly = true)
    public CvPdf generate(UUID id, String language) {
        CvResponse cv = cvService.get(id, language); // 404 si l'étudiant ou cette version du CV n'existe pas
        StudentProfileEntity student = students.findById(cv.getStudentId()).orElseThrow();
        // téléphone du compte (user-service), comme dans l'aperçu ; absent si le service ne répond pas.
        // Masqué si l'étudiant l'a choisi : user-service n'est alors pas appelé.
        String phone = !Boolean.FALSE.equals(cv.getShowPhone())
                ? users.findPhone(student.getUserId()).orElse(null) : null;
        // la photo n'apparaît que dans le CV français, et seulement si l'appelant peut la voir
        byte[] photo = Boolean.TRUE.equals(cv.getHasPhoto())
                ? photos.findById(student.getId()).map(StudentCvPhotoEntity::getData).orElse(null) : null;
        CvPdfRenderer.Result pdf = renderer.render(cv, student, phone, photo);
        return new CvPdf(fileName(student, cv.getLanguage()), new ByteArrayResource(pdf.content()));
    }

    /** « CV_Aminata_Diallo.pdf » ; « Resume_Aminata_Diallo.pdf » pour la version anglaise. */
    private static String fileName(StudentProfileEntity student, String language) {
        String prefix = CvPdfRenderer.ENGLISH.equals(language) ? "Resume " : "CV ";
        String name = prefix + student.getFirstName() + " " + student.getLastName();
        return Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9]+", "_") + ".pdf";
    }
}
