package com.roomscanner.provider.search;

import java.util.List;

/** One page of results. nextCursor is null on the last page. */
public record SearchProvidersResponse(List<ProviderSummary> providers, String nextCursor) {}