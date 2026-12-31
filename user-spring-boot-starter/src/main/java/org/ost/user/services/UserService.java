package org.ost.user.services;

import jakarta.validation.Valid;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.LastAdministratorException;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.core.RateLimiter;
import org.ost.platform.counter.spi.CounterPort;
import org.ost.platform.user.dto.SignUpDto;
import org.ost.platform.user.dto.UserDto;
import org.ost.platform.user.dto.UserFilterDto;
import org.ost.platform.user.dto.UserProfileDto;
import org.ost.platform.user.dto.UserSettingsDto;
import org.ost.platform.user.dto.UserSnapshotDto;
import org.ost.platform.user.model.EmailAddress;
import org.ost.platform.user.model.Role;
import org.ost.user.config.RegistrationProperties;
import org.ost.user.entity.User;
import org.ost.query.sort.OffsetPageable;
import org.ost.user.repository.UserExternalIdentityRepository;
import org.ost.user.repository.UserPreferencesRepository;
import org.ost.user.repository.UserRepository;
import org.ost.user.security.UserPrincipal;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** User domain logic: filtered queries, registration (every new account is a plain user; rate limits on failed and on successful registrations), profile update, soft-delete and retention purge (both remove the external identities of the account). */
@Slf4j
@Service
@Validated
public class UserService {

    private static final RateLimitDefinition REGISTRATION_FAILURES = new RateLimitDefinition("registration-failures", 5, Duration.ofMinutes(15));
    private static final String TOO_MANY_FAILURES = "Too many failed registration attempts, try again later";

    private final UserRepository            repository;
    private final UserPreferencesRepository preferencesRepository;
    private final UserExternalIdentityRepository identityRepository;
    private final PasswordEncoder           passwordEncoder;
    private final UserPreferencesService    preferencesService;
    private final ComponentFactory<AuditPort> auditPortFactory;
    private final RateLimiter registerLimiter;
    private final RateLimiter registrationLimiter;
    private final TransactionTemplate transactions;

    public UserService(@NonNull UserRepository repository,
                       @NonNull UserPreferencesRepository preferencesRepository,
                       @NonNull UserExternalIdentityRepository identityRepository,
                       @NonNull PasswordEncoder passwordEncoder,
                       @NonNull UserPreferencesService preferencesService,
                       @NonNull ComponentFactory<AuditPort> auditPortFactory,
                       @NonNull RegistrationProperties registrationProperties,
                       @NonNull ComponentFactory<CounterPort> counterPorts,
                       @NonNull PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.preferencesRepository = preferencesRepository;
        this.identityRepository = identityRepository;
        this.passwordEncoder = passwordEncoder;
        this.preferencesService = preferencesService;
        this.auditPortFactory = auditPortFactory;
        this.registerLimiter = RateLimiter.of(REGISTRATION_FAILURES, counterPorts);
        this.registrationLimiter = RateLimiter.of(new RateLimitDefinition("registrations", registrationProperties.maxPerHour(), Duration.ofHours(1)), counterPorts);
        this.transactions = new TransactionTemplate(transactionManager);
    }

    public List<UserDto> getFiltered(@Valid @NonNull UserFilterDto filter, int page, int size, @NonNull Sort sort) {
        return repository.findByFilter(filter, PageRequest.of(page, size, sort)).stream().map(User::toDto).toList();
    }

    public List<UserDto> getFilteredByOffset(@Valid @NonNull UserFilterDto filter, long offset, int limit, @NonNull Sort sort) {
        return repository.findByFilter(filter, new OffsetPageable(offset, limit, sort)).stream().map(User::toDto).toList();
    }

    public int count(@Valid @NonNull UserFilterDto filter) {
        return repository.countByFilter(filter).intValue();
    }

    /** Reads the account as active first, so one already deleted is not updated. */
    @Transactional
    public void save(@NonNull UserProfileDto dto, @NonNull Long actingUserId) {
        log.info("User profile update: id={}", dto.id());
        if (dto.role() != Role.ADMIN) {
            repository.lockAdministrators();
        }
        User existing = repository.findActiveById(dto.id()).orElseThrow();
        if (existing.getRole() == Role.ADMIN && dto.role() != Role.ADMIN) {
            requireAnotherAdministrator(existing.getId());
        }
        repository.updateProfile(dto);
        repository.findActiveById(dto.id()).ifPresent(updated ->
                auditPortFactory.ifAvailable(p -> p.captureUpdate(updated.getId(),
                        toSnapshot(updated),
                        actingUserId)));
    }

    /** Reads the account as active, so a soft-deleted one is not deleted again. */
    @Transactional
    public void delete(@NonNull Long userId, @NonNull Long actingUserId) {
        log.info("User delete: id={}", userId);
        repository.lockAdministrators();
        User before = repository.findActiveById(userId).orElseThrow();
        if (before.getRole() == Role.ADMIN) {
            requireAnotherAdministrator(userId);
        }
        if (repository.softDelete(userId, actingUserId) == 0) {
            throw new NoSuchElementException("User " + userId + " not found");
        }
        identityRepository.deleteByActorId(userId);
        auditPortFactory.ifAvailable(p -> p.captureDeletion(userId, toSnapshot(before), actingUserId));
    }

    private void requireAnotherAdministrator(Long leavingAdministratorId) {
        if (repository.countActiveAdministratorsExcluding(leavingAdministratorId) == 0) {
            throw new LastAdministratorException("Account " + leavingAdministratorId + " is the last active administrator");
        }
    }

    public Set<Long> findDeletedIds(@NonNull Set<Long> ids) {
        return repository.findDeletedIds(ids.toArray(new Long[0]));
    }

    public Set<Long> findIdsDeletedOlderThan(int retentionDays) {
        return Set.copyOf(repository.findIdsDeletedOlderThan(retentionDays));
    }

    @Transactional
    public void purge(@NonNull Set<Long> ids) {
        for (Long id : ids) {
            preferencesRepository.deleteByActorId(id);
            identityRepository.deleteByActorId(id);
            repository.deleteById(id);
        }
        log.info("User purge finished: purged={}", ids.size());
    }

    /** Owns its transaction, so the count of a taken e-mail is committed before the refusal is thrown; callers must not wrap it in one. */
    public void register(@Valid @NonNull SignUpDto dto, @NonNull String clientIp) {
        // Refuses a blocked address before the cost of hashing; the check that counts runs under the lock.
        registerLimiter.checkAllowed(clientIp, TOO_MANY_FAILURES);
        log.info("User register: email={}", dto.getEmail());
        String passwordHash = passwordEncoder.encode(dto.getPassword());
        boolean created = transactions.execute(status -> createAccount(dto, passwordHash, clientIp));
        if (!created) {
            throw new DuplicateKeyException("The e-mail is already registered");
        }
    }

    /** Runs in the registration transaction: the lock, both limit checks, the save or the count of a taken e-mail are one critical section. */
    private boolean createAccount(SignUpDto dto, String passwordHash, String clientIp) {
        repository.lockRegistrations();
        registerLimiter.checkAllowed(clientIp, TOO_MANY_FAILURES);
        registrationLimiter.checkAllowed(clientIp, "Too many registrations from this address, try again later");
        EmailAddress email = new EmailAddress(dto.getEmail());
        if (repository.existsByEmail(email)) {
            registerLimiter.recordFailure(clientIp);
            return false;
        }
        User newUser = User.builder()
                .name(dto.getName())
                .email(email.value())
                .passwordHash(passwordHash)
                .role(Role.USER)
                .build();
        User saved = repository.save(newUser);
        registrationLimiter.recordAttempt(clientIp);
        preferencesRepository.insertDefault(saved.getId());
        UserSettingsDto defaults = UserSettingsDto.defaultSettings();
        auditPortFactory.ifAvailable(p -> {
            p.captureCreation(saved.getId(), toSnapshot(saved),                       saved.getId());
            p.captureCreation(saved.getId(), preferencesService.toSettingsSnapshot(defaults), saved.getId());
        });
        return true;
    }

    public Optional<UserDto> findById(@NonNull Long id) {
        return repository.findById(id).map(User::toDto);
    }

    public Optional<UserDto> findActiveById(@NonNull Long id) {
        return repository.findActiveById(id).map(User::toDto);
    }

    public UserPrincipal toPrincipal(@NonNull User user) {
        return new UserPrincipal(user);
    }

    public Optional<User> findByEmail(@NonNull EmailAddress email) {
        return repository.findByEmail(email);
    }

    public Optional<UserDto> findDtoByEmail(@NonNull EmailAddress email) {
        return repository.findByEmail(email).map(User::toDto);
    }

    public Set<Long> findExistingIds(@NonNull Set<Long> ids) {
        return Set.copyOf(repository.findExistingIds(ids.toArray(new Long[0])));
    }

    public Map<Long, String> findActorNames(@NonNull Collection<Long> ids) {
        Set<Long> idSet = ids instanceof Set<Long> s ? s : new HashSet<>(ids);
        return repository.findActorNames(idSet.toArray(new Long[0]));
    }

    public Set<Long> findIdsByName(@NonNull String name) {
        return Set.copyOf(repository.findIdsByName(name));
    }

    public Map<Long, UserDto> findByIds(@NonNull Set<Long> ids) {
        return repository.findByIds(ids.toArray(new Long[0])).stream()
                .collect(Collectors.toMap(User::getId, User::toDto));
    }

    private static UserSnapshotDto toSnapshot(User user) {
        return new UserSnapshotDto(user.getName(), user.getEmail(), user.getRole().name());
    }
}
