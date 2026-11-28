package com.jlearning.core.identity.domain;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class CredentialRulesTest {

    @ParameterizedTest
    @ValueSource(strings = {"abc", "alice.smith", "user_01", "a-b-c", "ALICE"})
    void acceptsValidUsernames(String raw) {
        assertThat(Username.problemWith(raw)).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"ab", "has space", "emoji😀", "this-username-is-way-too-long-for-us"})
    void rejectsInvalidUsernames(String raw) {
        assertThat(Username.problemWith(raw)).isPresent();
    }

    @ParameterizedTest
    @ValueSource(strings = {"a@b.co", "first.last+tag@example.org"})
    void acceptsValidEmails(String raw) {
        assertThat(EmailAddress.problemWith(raw)).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"plainaddress", "a@b", "a b@c.com", "@example.com"})
    void rejectsInvalidEmails(String raw) {
        assertThat(EmailAddress.problemWith(raw)).isPresent();
    }

    @ParameterizedTest
    @ValueSource(strings = {"twelve chars", "correct horse battery staple"})
    void acceptsPasswordsOfAtLeastTwelveCharacters(String raw) {
        assertThat(PasswordPolicy.problemWith(raw)).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"short", "elevenchars", "            "})
    void rejectsShortOrBlankPasswords(String raw) {
        assertThat(PasswordPolicy.problemWith(raw)).isPresent();
    }

    @ParameterizedTest
    @ValueSource(ints = {73, 100})
    void rejectsPasswordsLongerThanBcryptAccepts(int length) {
        assertThat(PasswordPolicy.problemWith("x".repeat(length))).isPresent();
    }
}
