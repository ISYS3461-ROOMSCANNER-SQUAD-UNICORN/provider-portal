package com.roomscanner.provider.property;

import java.util.List;

/** Room filters for one page of branches. Empty lists mean "no filter". */
public record BranchSearchRequest(
        String city, String country, String keyword,
        List<String> providerTypes, List<String> bedTypes, List<String> services,
        int offset, int limit) {}