package com.saymuc.spotifymod.client;

import java.util.ArrayList;
import java.util.List;

/** An empty successful response is different from an unavailable service. */
record LookupResult<T>(List<T> items, Status status) {
    enum Status { SUCCESS, PARTIAL, FAILED }

    LookupResult {
        items = List.copyOf(items);
    }

    static <T> LookupResult<T> success(List<T> items) { return new LookupResult<>(items, Status.SUCCESS); }
    static <T> LookupResult<T> failure() { return new LookupResult<>(List.of(), Status.FAILED); }

    static <T> LookupResult<T> combine(List<LookupResult<T>> parts) {
        List<T> items = new ArrayList<>();
        int failed = 0;
        boolean incomplete = false;
        for (LookupResult<T> part : parts) {
            items.addAll(part.items());
            if (part.status() == Status.FAILED) failed++;
            if (part.status() != Status.SUCCESS) incomplete = true;
        }
        if (!parts.isEmpty() && failed == parts.size()) return failure();
        return new LookupResult<>(items, incomplete ? Status.PARTIAL : Status.SUCCESS);
    }
}
