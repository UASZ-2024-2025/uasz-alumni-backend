package com.uasz.alumni.user.service;

import com.uasz.alumni.user.config.AppProperties;
import com.uasz.alumni.user.exceptions.AccountAlreadyActiveException;
import com.uasz.alumni.user.exceptions.EmailAlreadyUsedException;
import com.uasz.alumni.user.exceptions.InvalidOrExpiredTokenException;
import com.uasz.alumni.user.exceptions.InvalidRegistrationDataException;
import com.uasz.alumni.user.exceptions.RoleNotAllowedException;
import com.uasz.alumni.user.exceptions.WeakPasswordException;
import com.uasz.alumni.user.model.EmailConfirmationToken;
import com.uasz.alumni.user.model.UserAccount;
import com.uasz.alumni.user.repository.EmailConfirmationTokenRepository;
import com.uasz.alumni.user.repository.UserAccountRepository;
import com.uasz.alumni.user.service.profile.ProfileProvisioningRequested;
import com.uasz.alumni.user.spi.model.RegisterRequest;
import com.uasz.alumni.user.spi.model.RoleName;
import com.uasz.alumni.user.spi.model.UserStatus;
import com.uasz.alumni.user.utils.PasswordPolicy;
import com.uasz.alumni.user.utils.TokenUtils;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** AL-18 : inscription, confirmation de l'adresse email et renvoi du lien de confirmation. */
@Service
public class RegistrationService {

    /** Rôles accessibles à l'auto-inscription. ADMINISTRATEUR est attribué par un administrateur, jamais ici. */
    static final Set<RoleName> SELF_REGISTRATION_ROLES =
            EnumSet.of(RoleName.ALUMNI, RoleName.ETUDIANT, RoleName.ENSEIGNANT, RoleName.ENTREPRISE);

    /** Rôles activés par un administrateur après la confirmation de l'adresse (ALUM-271). */
    static final Set<RoleName> APPROVAL_ROLES = EnumSet.of(RoleName.ENSEIGNANT);

    /** Rôles qui ont un profil dans alumni-student-company-service, créé à l'activation du compte (ALUM-83). */
    static final Set<RoleName> PROFILE_ROLES = EnumSet.of(RoleName.ETUDIANT, RoleName.ALUMNI);

    private static final int NAME_MAX_LENGTH = 100;
    private static final int EMAIL_MAX_LENGTH = 255;
    /** BCrypt ne lit que 72 octets : au-delà, Spring Security refuse le mot de passe (erreur 500 sinon). */
    static final int PASSWORD_MAX_BYTES = 72;
    private static final String EMAIL_UNIQUE_CONSTRAINT = "uq_users_email";

    private final UserAccountRepository users;
    private final EmailConfirmationTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;
    private final AppProperties properties;
    private final Clock clock;

    /** Au plus un email « compte existant » par heure et par adresse (ALUM-271). */
    static final java.time.Duration ACCOUNT_EXISTS_MAIL_INTERVAL = java.time.Duration.ofHours(1);

    public RegistrationService(UserAccountRepository users,
                               EmailConfirmationTokenRepository tokens,
                               PasswordEncoder passwordEncoder,
                               ApplicationEventPublisher events,
                               AppProperties properties,
                               Clock clock) {
        this.users = users;
        this.tokens = tokens;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Crée le compte au statut EN_ATTENTE et déclenche l'envoi du lien de confirmation. Si l'adresse a déjà un
     * compte, rien n'est créé et son titulaire reçoit un email : la réponse est la même dans les deux cas, pour ne
     * pas révéler quelles adresses sont inscrites (ALUM-271).
     */
    @Transactional
    public java.util.Optional<UserAccount> register(RegisterRequest request) {
        if (request == null) {
            throw new InvalidRegistrationDataException("La demande d'inscription est obligatoire.");
        }
        // champs absents ou hors limites : 400 métier, jamais de NullPointerException (500)
        String firstName = requireName(request.getFirstName(), "prénom");
        String lastName = requireName(request.getLastName(), "nom");
        String email = requireEmail(request.getEmail());
        requirePassword(request.getPassword());
        RoleName role = request.getRole();
        if (role == null) {
            throw new InvalidRegistrationDataException("Le rôle est obligatoire.");
        }
        if (!SELF_REGISTRATION_ROLES.contains(role)) {
            throw new RoleNotAllowedException();
        }
        if (users.existsByEmail(email)) {
            // au plus un email par heure et par adresse, réservé atomiquement en base
            Instant now = clock.instant();
            if (users.claimAccountExistsMail(email, now, now.minus(ACCOUNT_EXISTS_MAIL_INTERVAL)) == 1) {
                users.findByEmail(email).ifPresent(holder ->
                        events.publishEvent(new AccountExistsEmailRequested(email, holder.getFirstName())));
            }
            return java.util.Optional.empty();
        }

        UserAccount account = new UserAccount(
                email,
                passwordEncoder.encode(request.getPassword()),
                firstName,
                lastName,
                role,
                UserStatus.EN_ATTENTE,
                clock.instant());
        try {
            // flush immédiat : une inscription concurrente avec le même email échoue ici (contrainte unique)
            users.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            // seule la contrainte d'unicité de l'email signifie « déjà utilisé » ; toute autre violation est une vraie erreur
            if (violatesEmailUniqueness(e)) {
                // inscription concurrente avec la même adresse : l'autre demande a créé le compte et envoie son lien
                return java.util.Optional.empty();
            }
            throw e;
        }

        issueConfirmationToken(account);
        return java.util.Optional.of(account);
    }

    /**
     * Active le compte si le jeton est valide, non expiré et non utilisé. Pour un compte ETUDIANT ou
     * ALUMNI, demande ensuite la création de son profil dans alumni-student-company-service (ALUM-83) :
     * l'appel part après le commit, en asynchrone, et son échec n'annule pas l'activation.
     */
    @Transactional
    public void confirmEmail(String rawToken) {
        if (rawToken == null) {
            throw new InvalidOrExpiredTokenException();
        }
        Instant now = clock.instant();
        EmailConfirmationToken token = tokens.findByTokenHashWithUser(TokenUtils.sha256Hex(rawToken.trim()))
                .orElseThrow(InvalidOrExpiredTokenException::new);

        UserAccount account = token.getUser();
        if (token.isUsed() || token.isExpiredAt(now) || account.getStatus() != UserStatus.EN_ATTENTE) {
            throw new InvalidOrExpiredTokenException();
        }

        token.markUsed(now);
        tokens.save(token);
        if (APPROVAL_ROLES.contains(account.getRole())) {
            // un enseignant confirme son adresse, puis attend qu'un administrateur valide son compte
            account.verifyEmail(now);
            users.save(account);
            return;
        }
        account.activate(now);
        users.save(account);

        if (PROFILE_ROLES.contains(account.getRole())) {
            events.publishEvent(new ProfileProvisioningRequested(account.getId(), account.getRole(),
                    account.getFirstName(), account.getLastName(), account.getEmail()));
        }
    }

    /**
     * Renvoie un lien de confirmation. Pour ne pas révéler quelles adresses ont un compte, une adresse
     * inconnue (ou un compte suspendu/inactif) est ignorée sans erreur. Seul un compte déjà actif est
     * signalé (409), comme l'exige le contrat.
     */
    @Transactional
    public void resendConfirmation(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new InvalidRegistrationDataException("L'adresse email est obligatoire.");
        }
        users.findByEmail(normalizeEmail(rawEmail)).ifPresent(account -> {
            if (account.getStatus() == UserStatus.ACTIF) {
                throw new AccountAlreadyActiveException();
            }
            if (account.getStatus() == UserStatus.EN_ATTENTE && !account.isAwaitingApproval()) {
                issueConfirmationToken(account);
            }
        });
    }

    private void issueConfirmationToken(UserAccount account) {
        tokens.deleteAllByUserId(account.getId());

        Instant now = clock.instant();
        String rawToken = TokenUtils.generateToken();
        tokens.save(new EmailConfirmationToken(
                account,
                TokenUtils.sha256Hex(rawToken),
                now,
                now.plus(properties.confirmationTtl())));

        events.publishEvent(new ConfirmationEmailRequested(account.getEmail(), account.getFirstName(), rawToken));
    }

    /** Nom ou prénom : obligatoire (ni absent ni composé d'espaces) et limité à la taille de la colonne. */
    private static String requireName(String value, String label) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidRegistrationDataException("Le " + label + " est obligatoire.");
        }
        if (trimmed.length() > NAME_MAX_LENGTH) {
            throw new InvalidRegistrationDataException(
                    "Le " + label + " ne doit pas dépasser " + NAME_MAX_LENGTH + " caractères.");
        }
        return trimmed;
    }

    private static String requireEmail(String value) {
        if (value == null || value.isBlank()) {
            throw new InvalidRegistrationDataException("L'adresse email est obligatoire.");
        }
        String email = normalizeEmail(value);
        if (email.length() > EMAIL_MAX_LENGTH) {
            throw new InvalidRegistrationDataException(
                    "L'adresse email ne doit pas dépasser " + EMAIL_MAX_LENGTH + " caractères.");
        }
        return email;
    }

    /** BCrypt ne lit que 72 octets : la limite se compte en octets UTF-8, pas en caractères. */
    private static void requirePassword(String value) {
        if (value == null || value.isEmpty()) {
            throw new InvalidRegistrationDataException("Le mot de passe est obligatoire.");
        }
        if (value.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES) {
            throw new InvalidRegistrationDataException(
                    "Le mot de passe ne doit pas dépasser " + PASSWORD_MAX_BYTES + " octets.");
        }
        if (!PasswordPolicy.isValid(value)) {
            throw new WeakPasswordException(HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Vrai si l'erreur vient de la contrainte d'unicité de l'email. On lit d'abord le nom de contrainte
     * fourni par Hibernate ; à défaut, on cherche le nom dans les messages (sans tenir compte de la casse).
     */
    private static boolean violatesEmailUniqueness(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof org.hibernate.exception.ConstraintViolationException violation
                    && violation.getConstraintName() != null) {
                return violation.getConstraintName().toLowerCase(Locale.ROOT).contains(EMAIL_UNIQUE_CONSTRAINT);
            }
            String message = t.getMessage();
            if (message != null && message.toLowerCase(Locale.ROOT).contains(EMAIL_UNIQUE_CONSTRAINT)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
