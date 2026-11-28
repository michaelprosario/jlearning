package com.jlearning.infrastructure.persistence.ingestionrun;

import com.jlearning.core.ingestion.domain.IngestionRun;
import com.jlearning.core.ingestion.domain.IngestionRunSummary;
import org.mapstruct.Mapper;

@Mapper
public interface IngestionRunDocumentMapper {

    IngestionRunDocument toDocument(IngestionRun run);

    IngestionRun toDomain(IngestionRunDocument document);

    /** For the run history, which is read without {@code sourceResults}. */
    IngestionRunSummary toSummary(IngestionRunDocument document);
}
