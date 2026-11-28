package com.jlearning.infrastructure.persistence.contentitem;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

interface SpringDataContentItemRepository extends MongoRepository<ContentItemDocument, UUID> {

    List<ContentItemDocument> findBySourceIdAndExternalIdIn(UUID sourceId, Collection<String> externalIds);

    long countBySourceId(UUID sourceId);
}
