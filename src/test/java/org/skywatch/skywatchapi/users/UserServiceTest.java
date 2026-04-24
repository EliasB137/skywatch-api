package org.skywatch.skywatchapi.users;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class UserServiceTest {

    @Test
    void resolveUserReturnsExistingUserWhenApiKeyHashAlreadyExists() {
        UserRepository repository = mock(UserRepository.class);
        UserService service = new UserService(repository);
        User existing = User.create("existing-hash");

        when(repository.findByApiKeyHash(any())).thenReturn(Optional.of(existing));

        User result = service.resolveUser("test-api-key");

        assertThat(result).isSameAs(existing);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void resolveUserCreatesUserWithSha256HashWhenApiKeyIsNew() {
        UserRepository repository = mock(UserRepository.class);
        UserService service = new UserService(repository);
        User saved = User.create("saved-hash");

        when(repository.findByApiKeyHash(any())).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any())).thenReturn(saved);

        User result = service.resolveUser("test-api-key");

        assertThat(result).isSameAs(saved);
        verify(repository).saveAndFlush(argThat(user ->
                user.getApiKeyHash().matches("[0-9a-f]{64}")
        ));
    }

    @Test
    void resolveUserLoadsWinnerWhenConcurrentCreateHitsUniqueConstraint() {
        UserRepository repository = mock(UserRepository.class);
        UserService service = new UserService(repository);
        User winner = User.create("winner-hash");

        when(repository.findByApiKeyHash(any()))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(winner));
        when(repository.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException("duplicate api_key_hash"));

        User result = service.resolveUser("test-api-key");

        assertThat(result).isSameAs(winner);
        verify(repository, times(2)).findByApiKeyHash(any());
    }

    @Test
    void resolveUserRethrowsIntegrityFailureWhenNoConcurrentWinnerExists() {
        UserRepository repository = mock(UserRepository.class);
        UserService service = new UserService(repository);
        DataIntegrityViolationException failure = new DataIntegrityViolationException("constraint failure");

        when(repository.findByApiKeyHash(any())).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any())).thenThrow(failure);

        assertThatThrownBy(() -> service.resolveUser("test-api-key"))
                .isSameAs(failure);
    }
}
