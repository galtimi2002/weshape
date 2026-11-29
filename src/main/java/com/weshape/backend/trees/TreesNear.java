package com.weshape.backend.trees;

import java.util.List;

/**
 * Single trees around a place, nearest first: mapped ones (OpenStreetMap, natural=tree) and the
 * tree tops seen in the canopy height map (Meta and WRI).
 *
 * @param trees       the trees within {@link TreeData#NEAR_M} m
 * @param attribution what the map data must credit
 */
public record TreesNear(List<Tree> trees, String attribution) {

    /**
     * One tree.
     *
     * @param id        stable id, e.g. "osm-n123"
     * @param heightM   from its height tag, when the mapper gave one
     * @param distanceM from the place
     * @param source    "osm" (mapped by someone) or "satellite" (a tree top in the canopy height map)
     */
    public record Tree(String id, double lat, double lon, Double heightM, double distanceM, String source) {
    }
}
