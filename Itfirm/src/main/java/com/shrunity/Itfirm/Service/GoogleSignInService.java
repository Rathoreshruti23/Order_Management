package com.shrunity.Itfirm.Service;

import com.shrunity.Itfirm.Repository.UserRepository;
import com.shrunity.Itfirm.Service.GoogleTokenVerifier.GoogleAccount;
import com.shrunity.Itfirm.entity.Role;
import com.shrunity.Itfirm.entity.User;
import com.shrunity.Itfirm.exception.GoogleSignInException;
import com.shrunity.Itfirm.util.LinkToken;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Finds the customer behind a Google account, or creates one. */
@Service
@RequiredArgsConstructor
public class GoogleSignInService {

    /** passwordRemoved is whether an earlier password of the account stopped working. */
    public record SignIn(User user, boolean isNew, boolean passwordRemoved) {
    }

    private final GoogleTokenVerifier verifier;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transaction;
    private final EmailConfirmationService emailConfirmationService;

    public SignIn signIn(String idToken) {
        GoogleAccount google = verifier.verify(idToken);
        SignIn result = null;
        for (int triesLeft = 2; result == null; triesLeft--) {
            try {
                result = transaction.execute(status -> findOrCreate(google));
            } catch (DataIntegrityViolationException | ConcurrencyFailureException e) {
                // The same person signed up twice at the same moment, or the database cancelled one of two changes
                if (triesLeft == 0) {
                    throw e;
                }
            }
        }
        if (result.isNew()) {
            emailConfirmationService.sendLink(result.user()); // only if Google can't vouch for the address
        }
        return result;
    }

    private SignIn findOrCreate(GoogleAccount google) {
        User user = userRepository.findByGoogleId(google.id()).orElse(null);
        if (user != null) {
            return new SignIn(enabled(user), false, false);
        }
        // Locks only an account that exists. Locking a missing one makes MySQL block other new customers.
        if (!userRepository.existsByEmail(google.email())) {
            return new SignIn(create(google), true, false);
        }
        user = userRepository.findByEmailForUpdate(google.email()).orElseThrow();
        if (google.id().equals(user.getGoogleId())) { // connected by another request a moment ago
            return new SignIn(enabled(user), false, false);
        }
        // Someone else may have the address by now, or the database may see two different addresses as the same
        if (!google.ownsEmail() || user.getGoogleId() != null || !user.getEmail().equalsIgnoreCase(google.email())) {
            throw new GoogleSignInException("There's already an account with this email address. Sign in with your "
                    + "password, or use \"Forgot password?\".");
        }
        enabled(user);
        user.setGoogleId(google.id());
        boolean unproven = !user.isEmailConfirmed();
        if (unproven) {
            // Whoever chose the password never showed that the address is theirs, and may be waiting for its owner
            // to start using the account. This also ends every session, see JwtUtil.
            removePassword(user);
            user.setResetTokenHash(null);
            user.setFullName(google.name());
            user.setEmailConfirmed(true);
        }
        return new SignIn(user, false, unproven);
    }

    private User create(GoogleAccount google) {
        User user = new User();
        user.setGoogleId(google.id());
        user.setEmail(google.email());
        user.setFullName(google.name());
        user.setRole(Role.ROLE_USER);
        user.setEmailConfirmed(google.ownsEmail());
        removePassword(user);
        return userRepository.saveAndFlush(user);
    }

    /** Nobody knows the new one. The customer can still choose their own through "Forgot password?". */
    private void removePassword(User user) {
        user.setPassword(passwordEncoder.encode(LinkToken.create()));
    }

    private static User enabled(User user) {
        if (!user.isEnabled()) {
            throw new GoogleSignInException("This account is turned off. Please contact us.");
        }
        return user;
    }
}
