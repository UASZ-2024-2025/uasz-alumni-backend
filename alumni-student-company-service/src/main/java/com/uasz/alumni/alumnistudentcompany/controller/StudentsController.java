package com.uasz.alumni.alumnistudentcompany.controller;

import com.uasz.alumni.alumnistudentcompany.model.CvFileEntity;
import com.uasz.alumni.alumnistudentcompany.model.StudentCvPhotoEntity;
import com.uasz.alumni.alumnistudentcompany.service.CvFileService;
import com.uasz.alumni.alumnistudentcompany.service.StudentCvPdfService;
import com.uasz.alumni.alumnistudentcompany.service.StudentCvPhotoService;
import com.uasz.alumni.alumnistudentcompany.service.StudentCvService;
import com.uasz.alumni.alumnistudentcompany.service.StudentProfileService;
import com.uasz.alumni.alumnistudentcompany.spi.api.StudentsApi;
import com.uasz.alumni.alumnistudentcompany.spi.model.AvailabilityStatus;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvFile;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvRequest;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvResponse;
import com.uasz.alumni.alumnistudentcompany.spi.model.StudentPagedResponse;
import com.uasz.alumni.alumnistudentcompany.spi.model.StudentProfile;
import com.uasz.alumni.alumnistudentcompany.spi.model.StudentProfileUpdateRequest;
import com.uasz.alumni.alumnistudentcompany.spi.model.CvVisibilityRequest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class StudentsController implements StudentsApi {

    private final StudentProfileService studentProfileService;
    private final StudentCvService studentCvService;

    private final StudentCvPdfService studentCvPdfService;
    private final StudentCvPhotoService studentCvPhotoService;
    private final CvFileService cvFileService;

    public StudentsController(StudentProfileService studentProfileService, StudentCvService studentCvService,
            StudentCvPdfService studentCvPdfService, StudentCvPhotoService studentCvPhotoService,
            CvFileService cvFileService) {
        this.studentProfileService = studentProfileService;
        this.studentCvService = studentCvService;
        this.studentCvPdfService = studentCvPdfService;
        this.studentCvPhotoService = studentCvPhotoService;
        this.cvFileService = cvFileService;
    }

    @Override
    public ResponseEntity<StudentPagedResponse> searchStudents(String query, String specialty, Integer graduationYear,
            AvailabilityStatus availability, Integer page, Integer size) {
        return ResponseEntity
                .ok(studentProfileService.search(query, specialty, graduationYear, availability, page, size));
    }

    @Override
    public ResponseEntity<StudentProfile> getStudentById(UUID id) {
        return ResponseEntity.ok(studentProfileService.getById(id));
    }

    @Override
    public ResponseEntity<StudentProfile> updateStudentProfile(UUID id,
            StudentProfileUpdateRequest studentProfileUpdateRequest) {
        return ResponseEntity.ok(studentProfileService.update(id, studentProfileUpdateRequest));
    }

    @Override
    public ResponseEntity<CvResponse> getStudentCv(UUID id, String language) {
        return ResponseEntity.ok(studentCvService.get(id, language));
    }

    @Override
    public ResponseEntity<List<CvResponse>> listStudentCvs(UUID id) {
        return ResponseEntity.ok(studentCvService.list(id));
    }

    @Override
    public ResponseEntity<StudentProfile> updateStudentCvVisibility(UUID id, CvVisibilityRequest request) {
        return ResponseEntity.ok(studentProfileService.updateCvVisibility(id, Boolean.TRUE.equals(request.getHidden())));
    }

    @Override
    public ResponseEntity<CvResponse> updateStudentCv(UUID id, CvRequest cvRequest) {
        return ResponseEntity.ok(studentCvService.update(id, cvRequest));
    }

    @Override
    public ResponseEntity<Resource> downloadStudentCvPdf(UUID id, String language) {
        StudentCvPdfService.CvPdf pdf = studentCvPdfService.generate(id, language);
        return pdf(ContentDisposition.attachment().filename(pdf.fileName()), pdf.content());
    }

    @Override
    public ResponseEntity<CvFile> uploadCvFile(MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cvFileService.upload(file));
    }

    @Override
    public ResponseEntity<CvFile> getMyCvFile() {
        return ResponseEntity.ok(cvFileService.mine());
    }

    @Override
    public ResponseEntity<Void> deleteMyCvFile() {
        cvFileService.deleteMine();
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<Resource> downloadCvFile(UUID id) {
        CvFileEntity file = cvFileService.get(id);
        // nom choisi par l'auteur : peut contenir des accents
        return pdf(ContentDisposition.attachment().filename(file.getFileName(), StandardCharsets.UTF_8),
                new ByteArrayResource(file.getData()));
    }

    /** CV en PDF : donnée personnelle, jamais mise en cache. */
    private static ResponseEntity<Resource> pdf(ContentDisposition.Builder disposition, Resource content) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.build().toString())
                .body(content);
    }

    @Override
    public ResponseEntity<Resource> getStudentCvPhoto(UUID id) {
        StudentCvPhotoEntity photo = studentCvPhotoService.get(id);
        // Donnée personnelle : jamais mise en cache par un proxy ni par le navigateur.
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.getContentType()))
                .cacheControl(CacheControl.noStore())
                .body(new ByteArrayResource(photo.getData()));
    }

    @Override
    public ResponseEntity<Void> updateStudentCvPhoto(UUID id, MultipartFile file) {
        studentCvPhotoService.replace(id, file);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<Void> deleteStudentCvPhoto(UUID id) {
        studentCvPhotoService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
