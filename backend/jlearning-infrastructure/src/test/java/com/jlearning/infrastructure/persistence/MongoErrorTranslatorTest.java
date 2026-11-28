package com.jlearning.infrastructure.persistence;

import com.jlearning.core.shared.StaleEntityException;
import com.jlearning.core.shared.UniqueConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MongoErrorTranslatorTest {

    private static final Map<String, String> FIELDS = Map.of("ux_users_email", "email", "ux_users_username", "username");

    @Test
    void duplicateKeyNamesTheFieldOfTheViolatedIndex() {
        assertThatThrownBy(() -> MongoErrorTranslator.translate(FIELDS, () -> {
            throw new DuplicateKeyException("E11000 duplicate key error collection: jlearning.users index: ux_users_email dup key");
        }))
                .isInstanceOfSatisfying(UniqueConstraintViolationException.class,
                        e -> assertThat(e.getField()).isEqualTo("email"));
    }

    @Test
    void optimisticLockFailureBecomesStaleEntity() {
        assertThatThrownBy(() -> MongoErrorTranslator.translate(FIELDS, () -> {
            throw new OptimisticLockingFailureException("version mismatch");
        })).isInstanceOf(StaleEntityException.class);
    }

    @Test
    void passesResultsThrough() {
        assertThat(MongoErrorTranslator.translate(FIELDS, () -> "ok")).isEqualTo("ok");
    }
}
