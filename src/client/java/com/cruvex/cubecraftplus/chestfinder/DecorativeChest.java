package com.cruvex.cubecraftplus.chestfinder;

import net.minecraft.core.BlockPos;

/** A chest that is always in the main lobby, so never the hidden one. */
public record DecorativeChest(int x, int y, int z) {

    public BlockPos pos() {
        return new BlockPos(x, y, z);
    }
}
