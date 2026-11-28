package com.jlearning.infrastructure.persistence.user;

import com.jlearning.core.identity.domain.EmailAddress;
import com.jlearning.core.identity.domain.PasswordHash;
import com.jlearning.core.identity.domain.User;
import com.jlearning.core.identity.domain.Username;
import org.mapstruct.Mapper;

@Mapper
public interface UserDocumentMapper {

    UserDocument toDocument(User user);

    User toDomain(UserDocument document);

    default String fromUsername(Username username) {
        return username == null ? null : username.value();
    }

    default Username toUsername(String value) {
        return value == null ? null : new Username(value);
    }

    default String fromEmail(EmailAddress email) {
        return email == null ? null : email.value();
    }

    default EmailAddress toEmail(String value) {
        return value == null ? null : new EmailAddress(value);
    }

    default String fromHash(PasswordHash hash) {
        return hash == null ? null : hash.value();
    }

    default PasswordHash toHash(String value) {
        return value == null ? null : new PasswordHash(value);
    }
}
