package com.uasz.alumni.joboffer.service;

import com.uasz.alumni.joboffer.exceptions.ApiException;
import com.uasz.alumni.joboffer.model.JobApplication;
import com.uasz.alumni.joboffer.model.Offer;
import com.uasz.alumni.joboffer.repository.JobApplicationRepository;
import com.uasz.alumni.joboffer.repository.OfferRepository;
import com.uasz.alumni.joboffer.security.AuthenticatedUser;
import com.uasz.alumni.joboffer.spi.model.ApplicationCreateRequest;
import com.uasz.alumni.joboffer.spi.model.ApplicationStatus;
import com.uasz.alumni.joboffer.spi.model.OfferStatus;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

/**
 * ALUM-172 : dépôt d'une candidature par l'étudiant et suivi de ses candidatures.
 *
 * <ul>
 *   <li>Un ETUDIANT ou un ALUMNI (ALUM-273) postule, et seulement pour lui-même ({@code studentId} = son compte) ;
 *       jamais à une offre qu'il a publiée. Il joint au plus un CV : une version de son CV de la plateforme
 *       ({@code cvId}) ou un PDF importé ({@code cvFileId}), qui doit être le sien (vérifié auprès
 *       d'alumni-student-company-service).</li>
 *   <li>L'offre doit être OPEN et son échéance non dépassée ; une seule candidature par offre (409).</li>
 *   <li>Le recruteur (auteur de l'offre) est notifié après le commit.</li>
 * </ul>
 */
@Service
public class ApplicationSubmissionService {

    static final int MAX_COVER_LETTER = 5000;
    static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> CANDIDATES = Set.of("ETUDIANT", "ALUMNI");
    private static final String ADMIN = "ADMINISTRATEUR";

    private final OfferRepository offers;
    private final JobApplicationRepository applications;
    private final ApplicationEventPublisher events;
    private final CandidateCvs cvs;

    public ApplicationSubmissionService(OfferRepository offers, JobApplicationRepository applications,
                                        ApplicationEventPublisher events, CandidateCvs cvs) {
        this.offers = offers;
        this.applications = applications;
        this.events = events;
        this.cvs = cvs;
    }

    @Transactional
    public JobApplication submit(UUID offerId, ApplicationCreateRequest request, AuthenticatedUser caller) {
        if (!CANDIDATES.contains(caller.role())) {
            throw forbidden("Seuls les étudiants et les Alumni peuvent postuler à une offre");
        }
        if (request.getStudentId() != null && !request.getStudentId().equals(caller.id())) {
            throw forbidden("On ne postule que pour soi-même");
        }
        if (request.getCvId() != null && request.getCvFileId() != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Joignez soit votre CV de la plateforme (cvId), soit un CV importé (cvFileId)");
        }
        Offer offer = offers.findById(offerId).orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "OFFER_NOT_FOUND", "Offre introuvable : " + offerId));
        if (caller.id().equals(offer.getPublisherId())) {
            throw forbidden("Vous ne pouvez pas postuler à une offre que vous avez publiée");
        }
        LocalDate deadline = offer.getDeadline();
        if (offer.getStatus() != OfferStatus.OPEN || (deadline != null && deadline.isBefore(LocalDate.now()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "OFFER_NOT_OPEN",
                    "Cette offre n'accepte plus de candidatures");
        }
        if (applications.existsByOfferIdAndStudentId(offerId, caller.id())) {
            throw alreadyApplied();
        }
        String coverLetter = request.getCoverLetter() == null ? null : request.getCoverLetter().trim();
        if (coverLetter != null && coverLetter.length() > MAX_COVER_LETTER) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "coverLetter : " + MAX_COVER_LETTER + " caractères maximum");
        }
        requireOwnCv(request, caller);

        JobApplication application = new JobApplication(offer, caller.id(), displayName(caller), request.getCvId(),
                request.getCvFileId(), coverLetter == null || coverLetter.isEmpty() ? null : coverLetter);
        try {
            applications.saveAndFlush(application);
        } catch (DataIntegrityViolationException e) {
            // double clic : la contrainte uq_applications_offer_student a refusé la seconde insertion
            throw alreadyApplied();
        }
        events.publishEvent(new ApplicationSubmitted(application.getId(), offer.getPublisherId(), offer.getTitle(),
                application.getStudentName()));
        return application;
    }

    /** Le CV joint doit être celui du candidat : jamais le CV d'un autre (ALUM-273). */
    private void requireOwnCv(ApplicationCreateRequest request, AuthenticatedUser caller) {
        if (request.getCvId() == null && request.getCvFileId() == null) {
            return;
        }
        boolean own;
        try {
            own = request.getCvId() != null
                    ? cvs.ownsCv(caller.id(), request.getCvId())
                    : cvs.ownsFile(request.getCvFileId());
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "STUDENT_SERVICE_UNAVAILABLE",
                    "CV momentanément invérifiable, réessayez plus tard");
        }
        if (!own) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CV", "Joignez l'un de vos propres CV");
        }
    }

    /**
     * Retrait par l'étudiant (ALUM-271) : tant que la candidature n'est pas décidée (acceptée ou refusée).
     * Elle est supprimée : l'étudiant peut postuler de nouveau tant que l'offre est ouverte.
     */
    @Transactional
    public void withdraw(UUID applicationId, AuthenticatedUser caller) {
        JobApplication application = applications.findById(applicationId).orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "APPLICATION_NOT_FOUND", "Candidature introuvable : " + applicationId));
        if (!CANDIDATES.contains(caller.role()) || !application.getStudentId().equals(caller.id())) {
            throw forbidden("Seul l'auteur de la candidature peut la retirer");
        }
        if (application.getStatus() == ApplicationStatus.ACCEPTED
                || application.getStatus() == ApplicationStatus.REJECTED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "APPLICATION_DECIDED",
                    "Cette candidature a déjà reçu une réponse : elle ne peut plus être retirée");
        }
        applications.delete(application);
    }

    /**
     * Étudiant ou Alumni : ses propres candidatures uniquement ({@code studentId} absent ou égal à son compte).
     * Administrateur : celles d'un étudiant, ou toutes.
     */
    @Transactional(readOnly = true)
    public Page<JobApplication> listMine(UUID studentId, ApplicationStatus status, Integer page, Integer size,
                                         AuthenticatedUser caller) {
        UUID target;
        if (CANDIDATES.contains(caller.role())) {
            if (studentId != null && !studentId.equals(caller.id())) {
                throw forbidden("On ne consulte que ses propres candidatures");
            }
            target = caller.id();
        } else if (ADMIN.equals(caller.role())) {
            target = studentId;
        } else {
            throw forbidden("Seuls les étudiants, les Alumni et l'administration consultent ce suivi");
        }

        int pageNumber = page == null ? 0 : page;
        int pageSize = size == null ? 20 : size;
        if (pageNumber < 0 || pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "page doit être positif et size compris entre 1 et " + MAX_PAGE_SIZE);
        }
        Pageable pageable = PageRequest.of(pageNumber, pageSize, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        if (target == null) {
            return status == null ? applications.findAllBy(pageable) : applications.findByStatus(status, pageable);
        }
        return status == null
                ? applications.findByStudentId(target, pageable)
                : applications.findByStudentIdAndStatus(target, status, pageable);
    }

    private static String displayName(AuthenticatedUser caller) {
        return caller.name() != null && !caller.name().isBlank() ? caller.name().trim() : caller.email();
    }

    private static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    private static ApiException alreadyApplied() {
        return new ApiException(HttpStatus.CONFLICT, "APPLICATION_ALREADY_EXISTS", "Vous avez déjà postulé à cette offre");
    }
}
