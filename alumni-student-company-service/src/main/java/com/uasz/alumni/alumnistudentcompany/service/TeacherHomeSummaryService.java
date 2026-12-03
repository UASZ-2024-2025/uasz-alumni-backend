package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.security.CurrentUserProvider;
import com.uasz.alumni.alumnistudentcompany.spi.model.TeacherHomeSummary;
import java.util.function.IntSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

/**
 * Synthèse de la page d'accueil de l'enseignant connecté (ALUM-264) : compteurs calculés à chaque appel, sans
 * table ni copie.
 *
 * <ul>
 *   <li>{@code promotions} : effectifs par promotion, calculés par {@link PromotionService}.</li>
 *   <li>{@code unreadMessages} et {@code unreadNotifications} : notification-messaging-service, avec le JWT de
 *       l'utilisateur propagé. Service injoignable ou en erreur : 0 et un avertissement dans les logs.</li>
 *   <li>{@code openOffers} : 0 tant que job-offer-service n'est pas branché.</li>
 * </ul>
 */
@Service
public class TeacherHomeSummaryService {

    private static final Logger log = LoggerFactory.getLogger(TeacherHomeSummaryService.class);

    static final int NO_OFFER_SOURCE = 0;

    private final PromotionService promotions;
    private final MessagingClient messaging;
    private final CurrentUserProvider currentUser;

    public TeacherHomeSummaryService(PromotionService promotions, MessagingClient messaging,
                                     CurrentUserProvider currentUser) {
        this.promotions = promotions;
        this.messaging = messaging;
        this.currentUser = currentUser;
    }

    public TeacherHomeSummary summaryForCurrentUser() {
        String token = currentUser.requireBearerToken();
        return new TeacherHomeSummary()
            .promotions(promotions.list())
            .openOffers(NO_OFFER_SOURCE)
            .unreadNotifications(safeCount("Notifications non lues", () -> messaging.unreadNotifications(token)))
            .unreadMessages(safeCount("Messages non lus", () -> messaging.unreadMessages(token)));
    }

    private int safeCount(String label, IntSupplier source) {
        try {
            return source.getAsInt();
        } catch (RestClientException e) {
            log.warn("{} indisponibles (notification-messaging-service) : compteur à 0 - {}", label, e.getMessage());
            return 0;
        }
    }
}
