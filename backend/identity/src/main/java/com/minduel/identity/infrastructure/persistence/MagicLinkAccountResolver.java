package com.minduel.identity.infrastructure.persistence;

import com.minduel.identity.application.RedeemMagicLinkUseCase;
import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.IdentityProvider;
import com.minduel.identity.domain.IdentityProviderRepository;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Resolves or creates the account bound to a privacy-preserving magic-link email hash. */
@Component
public class MagicLinkAccountResolver implements RedeemMagicLinkUseCase.AccountResolverByEmail {
    static final String ISSUER = "minduel:magic-link";
    private final AccountRepository accounts;
    private final IdentityProviderRepository providers;

    public MagicLinkAccountResolver(AccountRepository accounts, IdentityProviderRepository providers) {
        this.accounts = accounts;
        this.providers = providers;
    }

    @Override
    @Transactional
    public Optional<Account> findOrCreateForEmailHash(byte[] emailLookupHash, Instant now) {
        String subject = Base64.getUrlEncoder().withoutPadding().encodeToString(emailLookupHash);
        Optional<IdentityProvider> existing = providers.findByIssuerAndSubject(ISSUER, subject);
        if (existing.isPresent()) {
            return accounts.findById(existing.get().accountId());
        }
        Account account = accounts.create(Account.active(UUID.randomUUID(), now));
        providers.link(
                new IdentityProvider(UUID.randomUUID(), account.id(), ISSUER, subject, Optional.empty(), true, now));
        return Optional.of(account);
    }
}
