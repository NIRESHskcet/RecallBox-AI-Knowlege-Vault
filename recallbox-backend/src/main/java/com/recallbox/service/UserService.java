package com.recallbox.service;

import com.recallbox.config.AppProperties;
import com.recallbox.entity.User;
import com.recallbox.exception.ApiException;
import com.recallbox.repository.RefreshTokenRepository;
import com.recallbox.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final AppProperties props;

    public UserService(UserRepository users, RefreshTokenRepository refreshTokens, AppProperties props) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.props = props;
    }

    /** Creates the account on first Google sign-in, otherwise refreshes the profile. Accounts pending deletion cannot sign in. */
    @Transactional
    public User upsertFromGoogle(String subject, String email, String displayName, String avatarUrl) {
        User user = users.findByGoogleSubject(subject).orElse(null);
        if (user == null) {
            user = new User();
            user.setGoogleSubject(subject);
        } else if (user.getDeletedAt() != null) {
            throw ApiException.forbidden("This account is scheduled for deletion.");
        }
        user.setEmail(email);
        user.setDisplayName(displayName);
        user.setAvatarUrl(avatarUrl);
        return users.save(user);
    }

    @Transactional(readOnly = true)
    public User getActive(UUID userId) {
        return users.findByIdAndDeletedAtIsNull(userId).orElseThrow(() -> ApiException.unauthenticated("The account no longer exists."));
    }

    /** DELETE /users/me: marks the account, revokes every session; the purge job removes all data after the configured delay. */
    @Transactional
    public void requestDeletion(UUID userId) {
        User user = getActive(userId);
        user.setDeletedAt(Instant.now());
        users.save(user);
        refreshTokens.revokeAllForUser(userId, Instant.now());
        log.info("Account deletion requested for user {}", userId);
    }

    /** Hard-deletes accounts whose grace period elapsed. Foreign keys cascade to every owned row (resources, chunks, embeddings, ...). */
    @Scheduled(fixedDelayString = "${recallbox.account.purge-interval}")
    @Transactional
    public void purgeDeletedAccounts() {
        Instant cutoff = Instant.now().minus(props.getAccount().getPurgeDelay());
        List<User> due = users.findByDeletedAtBefore(cutoff);
        for (User u : due) {
            users.delete(u);
            log.info("Purged account {}", u.getId());
        }
        refreshTokens.deleteExpiredBefore(Instant.now().minusSeconds(86_400));
    }
}
