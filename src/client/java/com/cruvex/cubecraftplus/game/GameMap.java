package com.cruvex.cubecraftplus.game;

/**
 * A map of a game, as the CubeCraft+ API defines it.
 *
 * @param name the name the sidebar shows under "Map:"
 * @param maxTeammateDistance party members further apart than this many blocks in the cages are on different teams
 */
public record GameMap(int gameId, String slug, String name, boolean active, int teamSize, int maxTeammateDistance) {
}
