package com.jlearning.infrastructure.persistence.contentsource;

import com.jlearning.core.catalog.domain.ContentSource;
import com.jlearning.core.catalog.domain.FeedLocator;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(imports = FeedLocator.class)
public interface ContentSourceDocumentMapper {

    @Mapping(target = "nameLower", source = "nameKey")
    @Mapping(target = "feedLocator", source = "feedLocator.value")
    @Mapping(target = "resolvedFeedUrl", source = "feedLocator.resolvedFeedUrl")
    ContentSourceDocument toDocument(ContentSource source);

    @Mapping(target = "feedLocator",
            expression = "java(new FeedLocator(document.getFeedLocator(), document.getResolvedFeedUrl()))")
    ContentSource toDomain(ContentSourceDocument document);
}
