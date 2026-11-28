package com.jlearning.infrastructure.persistence.ingestionrun;

import com.jlearning.core.ingestion.domain.RunStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.UUID;

interface SpringDataIngestionRunRepository extends MongoRepository<IngestionRunDocument, UUID> {

    List<IngestionRunDocument> findByStatus(RunStatus status);
}
