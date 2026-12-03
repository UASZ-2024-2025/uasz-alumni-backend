package com.uasz.alumni.alumnistudentcompany.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.uasz.alumni.alumnistudentcompany.security.CurrentUserProvider;
import com.uasz.alumni.alumnistudentcompany.spi.model.Promotion;
import com.uasz.alumni.alumnistudentcompany.spi.model.TeacherHomeSummary;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;

class TeacherHomeSummaryServiceTest {

    private PromotionService promotions;
    private MessagingClient messaging;
    private CurrentUserProvider currentUser;
    private TeacherHomeSummaryService service;

    @BeforeEach
    void setUp() {
        promotions = mock(PromotionService.class);
        messaging = mock(MessagingClient.class);
        currentUser = mock(CurrentUserProvider.class);
        when(currentUser.requireBearerToken()).thenReturn("jeton");
        service = new TeacherHomeSummaryService(promotions, messaging, currentUser);
    }

    @Test
    void agregueLesCompteursDeLUtilisateurConnecte() {
        List<Promotion> list = List.of(new Promotion().academicYear(2024).specialty("GL").graduateCount(12));
        when(promotions.list()).thenReturn(list);
        when(messaging.unreadMessages("jeton")).thenReturn(5);
        when(messaging.unreadNotifications("jeton")).thenReturn(2);

        TeacherHomeSummary s = service.summaryForCurrentUser();

        assertEquals(list, s.getPromotions());
        assertEquals(5, s.getUnreadMessages());
        assertEquals(2, s.getUnreadNotifications());
        assertEquals(0, s.getOpenOffers());
    }

    @Test
    void messagerieInjoignableDonneZero() {
        when(promotions.list()).thenReturn(List.of());
        when(messaging.unreadMessages("jeton")).thenThrow(new ResourceAccessException("down"));
        when(messaging.unreadNotifications("jeton")).thenThrow(new ResourceAccessException("down"));

        TeacherHomeSummary s = service.summaryForCurrentUser();

        assertEquals(0, s.getUnreadMessages());
        assertEquals(0, s.getUnreadNotifications());
    }
}
