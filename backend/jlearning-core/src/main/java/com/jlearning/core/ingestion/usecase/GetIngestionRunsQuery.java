package com.jlearning.core.ingestion.usecase;

/** ADM-03 run history, newest first. */
public record GetIngestionRunsQuery(Integer page, Integer pageSize) {
}
