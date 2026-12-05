package org.oagi.score.gateway.http.api.release_management.model;

/**
 * How many entries of a list a release has, whatever the filters of the list are (a release that has none is not listed).
 */
public record ReleaseCountRecord(String releaseNum, int count) {
}
