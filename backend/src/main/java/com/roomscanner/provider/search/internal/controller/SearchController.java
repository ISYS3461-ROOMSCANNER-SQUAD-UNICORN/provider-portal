package com.roomscanner.provider.search.internal.controller;

import com.roomscanner.provider.search.SearchApi;
import com.roomscanner.provider.search.SearchProvidersRequest;
import com.roomscanner.provider.search.SearchProvidersResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** SEARCH-01: CP searches our branches (contract §5.1). */
@RestController
@RequestMapping("/partner/v1/providers/search")
class SearchController {
    private final SearchApi search;

    SearchController(SearchApi search) { this.search = search; }

    @PostMapping
    SearchProvidersResponse searchProviders(@Valid @RequestBody SearchProvidersRequest request) {
        return search.searchProviders(request);
    }
}