import { Service, inject } from '@angular/core';
import { ApiClient } from '../../core/api/api-client';
import { ApiResult, PageResult } from '../../core/api/api.models';
import {
  BookmarkState,
  PodcastDetails,
  PodcastListItem,
  SearchPodcastsQuery,
} from './podcast.models';

/** Learner podcast and bookmark operations. The server takes the user from the access token. */
@Service()
export class PodcastsApi {
  private readonly api = inject(ApiClient);

  search(query: SearchPodcastsQuery): Promise<ApiResult<PageResult<PodcastListItem>>> {
    return this.api.post('/podcasts/search', query);
  }

  recent(page = 0, pageSize = 20): Promise<ApiResult<PageResult<PodcastListItem>>> {
    return this.api.post('/podcasts/recent', { page, pageSize });
  }

  details(podcastId: string): Promise<ApiResult<PodcastDetails>> {
    return this.api.post('/podcasts/details', { podcastId });
  }

  myBookmarks(page = 0, pageSize = 20): Promise<ApiResult<PageResult<PodcastListItem>>> {
    return this.api.post('/bookmarks/mine', { page, pageSize });
  }

  setBookmarked(podcastId: string, bookmarked: boolean): Promise<ApiResult<BookmarkState>> {
    return this.api.post(bookmarked ? '/bookmarks/add' : '/bookmarks/remove', { podcastId });
  }
}
