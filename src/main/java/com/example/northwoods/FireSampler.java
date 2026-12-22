package com.example.northwoods;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import java.util.*;

/** Amortized scan of the audible sphere, nearest blocks first, with active sources revalidated every tick. */
public final class FireSampler {
    static final int RADIUS=16, HEIGHT=8, BUDGET=512;
    /** Vanilla crackles that the recorded fire stands in for. */
    static final Set<String> REPLACED=Set.of("block.campfire.crackle","block.fire.ambient","block.furnace.fire_crackle",
        "block.blastfurnace.fire_crackle","block.smoker.smoke");
    static final List<BlockPos> OFFSETS=offsets();
    private BlockPos origin, groupedFrom;
    private int cursor;
    private final List<BlockPos> pending=new ArrayList<>();
    private List<BlockPos> found=List.of(), grouped=List.of();
    private List<List<BlockPos>> groups=List.of();
    private static List<BlockPos> offsets() {
        List<BlockPos> offsets=new ArrayList<>();
        for(int y=-HEIGHT;y<=HEIGHT;y++) for(int z=-RADIUS;z<=RADIUS;z++) for(int x=-RADIUS;x<=RADIUS;x++)
            if(x*x+y*y+z*z<RADIUS*RADIUS) offsets.add(new BlockPos(x,y,z));
        offsets.sort(Comparator.comparingDouble(p->p.distSqr(BlockPos.ZERO)));
        return List.copyOf(offsets);
    }
    public void reset() { origin=null; groupedFrom=null; cursor=0; pending.clear(); found=List.of(); grouped=List.of(); groups=List.of(); }
    public static boolean lit(Level level,BlockPos p) {
        return ClientChunks.loaded(level,p) && isLit(level.getBlockState(p));
    }
    static boolean isLit(net.minecraft.world.level.block.state.BlockState s) {
        return s.is(BlockTags.FIRE) || (s.getBlock() instanceof CampfireBlock || s.is(Blocks.FURNACE)
            ||s.is(Blocks.SMOKER)||s.is(Blocks.BLAST_FURNACE)) && s.hasProperty(BlockStateProperties.LIT)
            && s.getValue(BlockStateProperties.LIT);
    }
    public List<List<BlockPos>> tick(Level level, BlockPos listener) {
        if(origin==null || origin.distSqr(listener)>=64) { origin=listener.immutable(); cursor=0; pending.clear(); }
        for(int n=0;n<BUDGET && cursor<OFFSETS.size();n++,cursor++) {
            BlockPos p=origin.offset(OFFSETS.get(cursor));
            if(lit(level,p)) pending.add(p);
        }
        if(cursor==OFFSETS.size()) { found=List.copyOf(pending); pending.clear(); cursor=0; origin=listener.immutable(); }
        List<BlockPos> live=found.stream().filter(p -> p.distSqr(listener)<RADIUS*RADIUS && lit(level,p)).toList();
        if(!live.equals(grouped) || !listener.equals(groupedFrom)) {
            grouped=live; groupedFrom=listener.immutable();
            groups=FireGroups.nearest(live.stream().map(p->new FireGroups.Point(p.getX(),p.getY(),p.getZ())).toList(),
                new FireGroups.Point(listener.getX(),listener.getY(),listener.getZ()))
                .stream().map(g->g.stream().map(p->new BlockPos(p.x(),p.y(),p.z())).toList()).toList();
        }
        return groups;
    }
}
