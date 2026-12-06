package com.uasz.alumni.notificationmessaging.exceptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.uasz.alumni.notificationmessaging.spi.model.ErrorResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

/** Les erreurs 4xx du framework ne renvoient jamais le texte brut d'une exception Java (ALUM-271, F11). */
class GlobalExceptionHandlerMessagesTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @SuppressWarnings("unused")
    void endpoint(String body) {
        // cible de MethodParameter
    }

    private ErrorResponse handle(Exception ex, Object body, HttpStatusCode status) {
        ResponseEntity<Object> response = handler.handleExceptionInternal(ex, body, new HttpHeaders(), status, null);
        assertThat(response.getStatusCode()).isEqualTo(status);
        return (ErrorResponse) response.getBody();
    }

    @Test
    void invalidBody_listsTheFieldsSorted_withoutJavaDetails() throws Exception {
        BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Object(), "request");
        result.addError(new FieldError("request", "title", "ne doit pas être vide"));
        result.addError(new ObjectError("request", null));
        MethodParameter parameter = new MethodParameter(getClass().getDeclaredMethod("endpoint", String.class), 0);

        ErrorResponse error = handle(new MethodArgumentNotValidException(parameter, result), null, HttpStatus.BAD_REQUEST);

        assertThat(error.getCode()).isEqualTo(GlobalExceptionHandler.VALIDATION_ERROR);
        assertThat(error.getMessage()).isEqualTo("Données invalides : title : ne doit pas être vide ; valeur invalide");
    }

    @Test
    void invalidParameters_areDescribedTheSameWay() {
        HandlerMethodValidationException ex = mock(HandlerMethodValidationException.class);
        when(ex.getAllErrors()).thenReturn(List.of());

        ErrorResponse error = handle(ex, null, HttpStatus.BAD_REQUEST);

        assertThat(error.getCode()).isEqualTo(GlobalExceptionHandler.VALIDATION_ERROR);
        assertThat(error.getMessage()).isEqualTo("Données invalides.");
    }

    @Test
    void unreadableJson_hidesTheParserMessage() {
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException(
                "JSON parse error: Cannot deserialize value of type java.util.UUID", new MockHttpInputMessage(new byte[0]));

        ErrorResponse error = handle(ex, null, HttpStatus.BAD_REQUEST);

        assertThat(error.getCode()).isEqualTo(GlobalExceptionHandler.MALFORMED_REQUEST);
        assertThat(error.getMessage()).doesNotContain("java.").startsWith("Corps de la requête illisible");
    }

    @Test
    void otherErrors_useTheProblemDetail_orTheStandardReason() {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.METHOD_NOT_ALLOWED, "Méthode non prise en charge.");

        assertThat(handle(new IllegalStateException("interne"), detail, HttpStatus.METHOD_NOT_ALLOWED).getMessage())
                .isEqualTo("Méthode non prise en charge.");
        ErrorResponse sansDetail = handle(new IllegalStateException("interne"), null, HttpStatus.NOT_ACCEPTABLE);
        assertThat(sansDetail.getCode()).isEqualTo("NOT_ACCEPTABLE");
        assertThat(sansDetail.getMessage()).isEqualTo("Not Acceptable");
        ErrorResponse inconnu = handle(new IllegalStateException("interne"), null, HttpStatusCode.valueOf(499));
        assertThat(inconnu.getCode()).isEqualTo("HTTP_499");
        assertThat(inconnu.getMessage()).isEqualTo("Erreur");
    }
}
