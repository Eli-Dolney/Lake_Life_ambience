package com.example.northwoods;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** ClientLevel.hasChunk always answers true, so ask the chunk cache what has really arrived. */
final class ClientChunks {
    private ClientChunks() {}
    static boolean loaded(Level level, BlockPos p) {
        return level.getChunkSource().hasChunk(p.getX()>>4,p.getZ()>>4);
    }
}
