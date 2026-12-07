package com.mpsk.logstorage.application;

import com.mpsk.logstorage.api.dto.IngestRequest;
import com.mpsk.logstorage.domain.IngestionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    @Value("${logstorage.ingest.batch-size:500}")
    private int batchSize;

    public IngestionResult ingest(IngestRequest request) {
        return null;
    }
}