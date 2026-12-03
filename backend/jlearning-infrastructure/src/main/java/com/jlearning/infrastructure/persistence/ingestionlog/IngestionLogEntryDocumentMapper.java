package com.jlearning.infrastructure.persistence.ingestionlog;

import com.jlearning.core.ingestion.domain.IngestionLogEntry;
import org.mapstruct.Mapper;

@Mapper
public interface IngestionLogEntryDocumentMapper {

    IngestionLogEntryDocument toDocument(IngestionLogEntry entry);

    IngestionLogEntry toDomain(IngestionLogEntryDocument document);
}
