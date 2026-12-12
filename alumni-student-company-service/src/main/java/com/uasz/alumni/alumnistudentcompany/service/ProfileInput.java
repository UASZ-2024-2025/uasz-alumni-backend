package com.uasz.alumni.alumnistudentcompany.service;

import com.uasz.alumni.alumnistudentcompany.exceptions.ApiException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;

/** Nettoyage des saisies du profil Alumni. */
final class ProfileInput {

    static final int MAX_TAGS = 30;
    static final int MAX_TAG_LENGTH = 60;

    private ProfileInput() {
    }

    /** Sans espaces autour ; vide donne {@code null} ; trop long donne 400. */
    static String text(String field, String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw badRequest(field + " : " + max + " caractères maximum");
        }
        return trimmed;
    }

    /** Lien http(s) uniquement : il est affiché aux visiteurs. */
    static String url(String field, String value, int max) {
        String url = text(field, value, max);
        if (url != null && !url.matches("(?i)^https?://\\S+$")) {
            throw badRequest(field + " doit commencer par http:// ou https://");
        }
        return url;
    }

    /** Sans vides ni doublons (casse ignorée). */
    static List<String> tags(List<String> values) {
        Map<String, String> kept = new LinkedHashMap<>();
        for (String value : values == null ? List.<String>of() : values) {
            String tag = text("tags", value, MAX_TAG_LENGTH);
            if (tag != null) {
                kept.putIfAbsent(tag.toLowerCase(Locale.ROOT), tag);
            }
        }
        if (kept.size() > MAX_TAGS) {
            throw badRequest(MAX_TAGS + " mots-clés maximum");
        }
        return List.copyOf(kept.values());
    }

    static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }
}
