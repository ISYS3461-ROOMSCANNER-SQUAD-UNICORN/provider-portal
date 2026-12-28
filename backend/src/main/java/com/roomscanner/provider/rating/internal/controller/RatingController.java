package com.roomscanner.provider.rating.internal.controller;

import java.security.Principal;
import com.roomscanner.provider.rating.RatingApi;
import com.roomscanner.provider.rating.RatingCommentPage;
import com.roomscanner.provider.rating.RatingStatistics;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The provider comes from the login, never from the request, so nobody can read another provider's page. */
@RestController
@RequestMapping("/api/v1/ratings")
class RatingController {
    private final RatingApi ratings;

    RatingController(RatingApi ratings) { this.ratings = ratings; }

    @GetMapping
    RatingStatistics getStatistics(Principal principal) {
        return ratings.getStatistics(principal.getName());
    }

    @GetMapping("/comments")
    RatingCommentPage getComments(Principal principal, @RequestParam(required = false) String cursor) {
        return ratings.getComments(principal.getName(), cursor);
    }
}
