package com.jlearning.infrastructure.persistence;

import com.jlearning.core.shared.StaleEntityException;
import com.jlearning.core.shared.UniqueConstraintViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;

import java.util.Map;
import java.util.function.Supplier;

/** Turns Spring Data exceptions into the Core's persistence exceptions, so Core stays framework-free. */
public final class MongoErrorTranslator {

    private MongoErrorTranslator() {
    }

    /**
     * @param indexToField unique index name to the domain field it protects
     */
    public static <T> T translate(Map<String, String> indexToField, Supplier<T> action) {
        try {
            return action.get();
        } catch (DuplicateKeyException e) {
            throw new UniqueConstraintViolationException(fieldFor(indexToField, e.getMessage()), e);
        } catch (OptimisticLockingFailureException e) {
            throw new StaleEntityException(e.getMessage(), e);
        }
    }

    static String fieldFor(Map<String, String> indexToField, String message) {
        if (message != null) {
            for (Map.Entry<String, String> entry : indexToField.entrySet()) {
                if (message.contains(entry.getKey())) {
                    return entry.getValue();
                }
            }
        }
        return "unknown";
    }
}
