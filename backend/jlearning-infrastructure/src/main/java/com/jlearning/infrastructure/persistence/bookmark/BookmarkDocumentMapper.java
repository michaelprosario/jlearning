package com.jlearning.infrastructure.persistence.bookmark;

import com.jlearning.core.learning.domain.Bookmark;
import org.mapstruct.Mapper;

@Mapper
public interface BookmarkDocumentMapper {

    BookmarkDocument toDocument(Bookmark bookmark);

    Bookmark toDomain(BookmarkDocument document);
}
