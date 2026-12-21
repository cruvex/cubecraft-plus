package com.cruvex.cubecraftplus.chestfinder;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.stream.Stream;

/** Recognizes the lobby Easter Egg Gadget shape. */
final class EasterEggGadget {

    private EasterEggGadget() {
    }

    /** Whether the blocks {@link #surrounds} looks at are there yet, unloaded ones reading as air. */
    static boolean isReadable(Level level, BlockPos chest) {
        return corners(chest).allMatch(level::isLoaded);
    }

    static boolean surrounds(Level level, BlockPos chest) {
        BlockPos roof = chest.above(2);
        return isOneBlock(level, corners(chest))
                && isOneBlock(level, corners(chest.above()))
                && isOneBlock(level, Stream.of(roof, roof.north(), roof.east(), roof.south(), roof.west()));
    }

    private static Stream<BlockPos> corners(BlockPos center) {
        return Stream.of(center.offset(-1, 0, -1), center.offset(1, 0, -1),
                center.offset(-1, 0, 1), center.offset(1, 0, 1));
    }

    private static boolean isOneBlock(Level level, Stream<BlockPos> positions) {
        List<Block> blocks = positions.map(pos -> level.getBlockState(pos).getBlock()).distinct().toList();
        return blocks.size() == 1 && blocks.getFirst() != Blocks.AIR;
    }
}
