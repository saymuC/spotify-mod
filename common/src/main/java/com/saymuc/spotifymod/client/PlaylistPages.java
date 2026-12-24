package com.saymuc.spotifymod.client;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Bounded page traversal. Offsets count raw rows, not just supported URIs. */
final class PlaylistPages {
    static final int PAGE_SIZE = 120;
    static final int MAX_PAGES = 100;
    static final int METADATA_BATCH = 100;
    record Page(int offset, boolean more, String revision, List<String> rows) {}
    @FunctionalInterface interface Source { Page fetch(int offset) throws Exception; }

    static LookupResult<String> read(Source source, String prefix) throws Exception {
        List<String> result = new ArrayList<>();
        int offset = 0;
        String revision = null;
        for (int n = 0; n < MAX_PAGES; n++) {
            Page page;
            try {
                page = source.fetch(offset);
            } catch (Exception ex) {
                if (n == 0) throw ex;
                return new LookupResult<>(result, LookupResult.Status.PARTIAL);
            }
            if (page.offset() != offset || (revision != null && !revision.equals(page.revision())))
                return new LookupResult<>(result, LookupResult.Status.PARTIAL);
            revision = page.revision();
            for (String uri : page.rows())
                if (uri.startsWith(prefix)) result.add(uri);
            if (!page.more()) return LookupResult.success(result);
            if (page.rows().isEmpty()) break;
            offset += page.rows().size();
        }
        return new LookupResult<>(result, LookupResult.Status.PARTIAL);
    }

    /** Deduplicate requests, not displayed playlist entries. */
    static List<List<String>> batches(List<String> uris) {
        List<String> unique = new ArrayList<>(new LinkedHashSet<>(uris.stream().filter(s -> !s.isEmpty()).toList()));
        List<List<String>> result = new ArrayList<>();
        for (int i = 0; i < unique.size(); i += METADATA_BATCH)
            result.add(List.copyOf(unique.subList(i, Math.min(i + METADATA_BATCH, unique.size()))));
        return result;
    }
}
