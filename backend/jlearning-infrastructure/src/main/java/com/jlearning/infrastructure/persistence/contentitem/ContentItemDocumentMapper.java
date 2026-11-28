package com.jlearning.infrastructure.persistence.contentitem;

import com.jlearning.core.catalog.domain.ContentItem;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.time.Duration;

@Mapper
public interface ContentItemDocumentMapper {

    @Mapping(target = "durationSeconds", source = "duration")
    // Copied from the source by ContentItemSourceFields, not from the domain item.
    @Mapping(target = "sourceName", ignore = true)
    @Mapping(target = "sourceType", ignore = true)
    @Mapping(target = "sourceActive", ignore = true)
    ContentItemDocument toDocument(ContentItem item);

    @Mapping(target = "duration", source = "durationSeconds")
    ContentItem toDomain(ContentItemDocument document);

    default Long toSeconds(Duration duration) {
        return duration == null ? null : duration.toSeconds();
    }

    default Duration toDuration(Long seconds) {
        return seconds == null ? null : Duration.ofSeconds(seconds);
    }
}
