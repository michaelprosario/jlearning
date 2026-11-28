package com.jlearning.infrastructure.persistence.contentsource;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.UUID;

interface SpringDataContentSourceRepository extends MongoRepository<ContentSourceDocument, UUID> {

    boolean existsByNameLower(String nameLower);

    boolean existsByNameLowerAndIdNot(String nameLower, UUID id);

    boolean existsByFeedLocator(String feedLocator);

    boolean existsByFeedLocatorAndIdNot(String feedLocator, UUID id);
}
