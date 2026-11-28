package com.jlearning.infrastructure.persistence;

import com.jlearning.infrastructure.persistence.contentitem.ContentItemSourceFields;
import com.jlearning.infrastructure.persistence.contentsource.ContentSourceDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

/**
 * At startup, copies each source's name, type and status onto its items (DM-3). Fills the fields on
 * items imported before they existed, and repairs any drift. Only differing items are written, so
 * after the first start this is a quick no-op.
 */
@Component
public class ContentItemSourceBackfill implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ContentItemSourceBackfill.class);

    private final MongoTemplate mongo;
    private final ContentItemSourceFields sourceFields;

    public ContentItemSourceBackfill(MongoTemplate mongo, ContentItemSourceFields sourceFields) {
        this.mongo = mongo;
        this.sourceFields = sourceFields;
    }

    @Override
    public void run(ApplicationArguments args) {
        Query query = new Query();
        query.fields().include("name", "type", "status");
        long changed = 0;
        for (ContentSourceDocument source : mongo.find(query, ContentSourceDocument.class)) {
            changed += sourceFields.sync(source);
        }
        if (changed > 0) {
            log.info("Copied source details onto {} content item(s)", changed);
        }
    }
}
