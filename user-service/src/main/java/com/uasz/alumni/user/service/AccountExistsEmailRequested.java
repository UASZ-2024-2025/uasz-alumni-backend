package com.uasz.alumni.user.service;

/** Inscription avec une adresse déjà inscrite : email au titulaire du compte, après le commit (ALUM-271). */
public record AccountExistsEmailRequested(String email, String firstName) {
}
