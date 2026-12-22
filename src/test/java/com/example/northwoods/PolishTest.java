package com.example.northwoods;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;

/** Regression tests for the 0.6.0 fixes and additions. */
class PolishTest {
    private static final BlockState PLANKS=Blocks.OAK_PLANKS.defaultBlockState();
    private static final BlockPos LISTENER=new BlockPos(0,64,0);
    @BeforeAll static void bootstrap() { CabinLifeTest.bootstrap(); }

    @Test void wadingSwimmingAndBoatingAreNotUnderground() {
        var lake=new CabinLifeTest.Geometry(); lake.box(-20,60,-20,20,64,20,Blocks.WATER.defaultBlockState());
        assertFalse(lake.canSeeSky(LISTENER),"water dims the sky light at the feet");
        assertEquals(EnvironmentRules.Shelter.OUTDOORS,ShelterSampler.sample(lake,LISTENER).kind());
        assertEquals(EnvironmentRules.Shelter.OUTDOORS,ShelterSampler.sample(lake,LISTENER.below(2)).kind());
        var mud=new CabinLifeTest.Geometry(); mud.box(-9,64,-9,9,64,9,Blocks.MUD.defaultBlockState());
        assertEquals(EnvironmentRules.Shelter.OUTDOORS,ShelterSampler.sample(mud,LISTENER).kind());
        lake.box(-20,70,-20,20,70,20,Blocks.STONE.defaultBlockState());
        assertEquals(EnvironmentRules.Shelter.CAVE,ShelterSampler.sample(lake,LISTENER).kind(),"a flooded cave is still a cave");
    }
    @Test void roofRainReachesTheGroundFloorMoreQuietly() {
        var g=CabinLifeTest.cabin(PLANKS,PLANKS);
        assertEquals(1,ShelterSampler.sample(g,LISTENER).roofRain());
        g.box(-6,72,-6,6,72,6,PLANKS);
        float attic=ShelterSampler.sample(g,LISTENER).roofRain();
        assertTrue(attic>0 && attic<1);
        g.box(-6,73,-6,6,73,6,Blocks.OAK_LEAVES.defaultBlockState());
        assertEquals(0,ShelterSampler.sample(g,LISTENER).roofRain());
        assertEquals(0,CabinRules.roofRainGain(9));
    }
    @Test void oresAreNotRoofs() {
        assertFalse(ShelterSampler.craftedName("copper_ore")); assertFalse(ShelterSampler.craftedName("deepslate_copper_ore"));
        assertFalse(ShelterSampler.craftedName("raw_copper_block")); assertFalse(ShelterSampler.craftedName("stone"));
        for(String made:List.of("copper_block","stone_bricks","red_stained_glass","cut_sandstone","smooth_stone")) assertTrue(ShelterSampler.craftedName(made),made);
    }
    @Test void deepStructuresAreUnderground() {
        assertTrue(EnvironmentRules.buried(20,64)); assertFalse(EnvironmentRules.buried(64,69)); assertFalse(EnvironmentRules.buried(100,64));
    }
    @Test void aShortDipPausesCallsWithoutLosingTheSharedGap() {
        var s=new CallScheduler();
        s.ready("loon",true,20,()->400,true);
        for(int i=0;i<10;i++) s.ready("loon",true,20,()->400,true);
        assertEquals(200,s.countdowns().get("loon"));
        s.played("owl",2000,400);
        for(int i=0;i<10;i++) { s.tick(10); s.interruptAll(10); }
        assertTrue(s.countdowns().isEmpty(),"interrupted timers are not shown as counting");
        assertEquals(300,s.foregroundRemaining());
        s.ready("loon",true,20,()->9999,true);
        assertEquals(180,s.countdowns().get("loon"),"the countdown resumes");
        for(int i=0;i<20;i++) s.interruptAll(10);
        s.ready("loon",true,20,()->9999,true);
        assertEquals(9999,s.countdowns().get("loon"),"a sustained loss starts over");
    }
    @Test void briefInterruptionsDoNotAccumulate() {
        var s=new CallScheduler(); s.ready("loon",true,20,()->4000,true);
        for(int i=0;i<30;i++) { s.ready("loon",false,20,()->9999,true); s.ready("loon",true,20,()->9999,true); }
        assertEquals(4000-30*20,s.countdowns().get("loon"));
    }
    @Test void owlsKeepTheirHoursAndHabitat() {
        assertEquals("none",EnvironmentRules.owlBlock("none",true,18000,false));
        assertEquals("outside_owl_hours",EnvironmentRules.owlBlock("none",true,13499,false));
        assertEquals("outside_owl_hours",EnvironmentRules.owlBlock("none",true,22500,false));
        assertEquals("no_woodland_or_bog",EnvironmentRules.owlBlock("none",false,18000,false));
        assertEquals("rain",EnvironmentRules.owlBlock("none",true,18000,true));
        assertEquals("cave",EnvironmentRules.owlBlock("cave",true,18000,false));
        assertTrue(EnvironmentRules.answerChance(false,true)>EnvironmentRules.answerChance(false,false));
    }
    @Test void shoreRefinementLeavesNoGapBetweenSamples() {
        assertEquals(EnvironmentSampler.SPACING-1,EnvironmentSampler.REFINE);
    }
    @Test void hullWaterFollowsSpeedWithinLimits() {
        assertTrue(EnvironmentRules.hullGain(0)>0); assertTrue(EnvironmentRules.hullGain(.3)>EnvironmentRules.hullGain(0));
        assertEquals(EnvironmentRules.hullGain(.35),EnvironmentRules.hullGain(5));
    }
    @Test void fireScanCoversTheSphereNearestFirst() {
        assertEquals(BlockPos.ZERO,FireSampler.OFFSETS.getFirst());
        assertEquals(FireSampler.OFFSETS.size(),new HashSet<>(FireSampler.OFFSETS).size());
        // A sprint covers eight blocks in about 28 ticks; a slower scan restarts forever.
        assertTrue(FireSampler.OFFSETS.size()<=FireSampler.BUDGET*28,"size "+FireSampler.OFFSETS.size());
        assertTrue(FireSampler.REPLACED.containsAll(List.of("block.blastfurnace.fire_crackle","block.smoker.smoke")));
    }
    @Test void aBurningForestGroupsQuickly() {
        List<FireGroups.Point> fires=new ArrayList<>();
        for(int x=0;x<60;x++) for(int z=0;z<60;z++) fires.add(new FireGroups.Point(x,0,z));
        assertTimeoutPreemptively(java.time.Duration.ofSeconds(2),()->assertEquals(3600,FireGroups.nearest(fires,fires.getFirst()).getFirst().size()));
    }
    @Test void callsFadeOutAndLoopsEndOnRequest() {
        var event=net.minecraft.sounds.SoundEvents.CAMPFIRE_CRACKLE;
        var call=new ResponsiveCallSound(event,Vec3.ZERO,()->1f,null,1);
        assertFalse(call.isStopped()); call.tick(); call.fadeOut(); call.tick();
        assertFalse(call.isStopped(),"no hard cut");
        for(int i=0;i<20;i++) call.tick();
        assertTrue(call.isStopped());
        var fly=new MosquitoFlybySound(event,()->1f,0,()->Vec3.ZERO); fly.fadeOut();
        for(int i=0;i<6;i++) fly.tick();
        assertTrue(fly.isStopped());
        var loop=new FadingLoopSound(event,SoundSource.AMBIENT,()->1f,()->Vec3.ZERO,.01f);
        loop.tick(); loop.halt(); assertTrue(loop.isStopped());
    }

    private static JsonObject asset(String path) throws Exception {
        try(var in=PolishTest.class.getResourceAsStream("/assets/northwoodsambience/"+path)) {
            return JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
    @Test void everythingShownHasAnEnglishLabel() throws Exception {
        JsonObject lang=asset("lang/en_us.json");
        Set<String> needed=new TreeSet<>();
        asset("sounds.json").entrySet().forEach(e->needed.add(e.getValue().getAsJsonObject().get("subtitle").getAsString()));
        String cmd="commands.northwoodsambience.",opt="options.northwoodsambience.";
        for(var kind:EnvironmentRules.WaterKind.values()) needed.add(cmd+"water."+kind.name().toLowerCase(Locale.ROOT));
        for(var kind:EnvironmentRules.Shelter.values()) needed.add(cmd+"shelter."+kind.name().toLowerCase(Locale.ROOT));
        Path src=Path.of(System.getProperty("northwoods.sources"));
        for(String side:List.of("north","south","east","west")) needed.add(cmd+"opening."+side);
        String director=Files.readString(src.resolve("AmbienceDirector.java"));
        collect(director,"maintainBed\\(mc,\"(\\w+)\"",cmd+"layer.",needed); needed.add(cmd+"layer.fire");
        collect(director,"(?:blocks.put|schedule.played)\\(\"(\\w+)\"",cmd+"call.",needed);
        collect(Files.readString(src.resolve("AmbienceCommands.java")),"text\\(\"([a-z_]+)\"",cmd,needed);
        collect(Files.readString(src.resolve("AmbienceCommands.java")),"line\\(source, \"([a-z_]+)\"",cmd+"label.",needed);
        String screen=Files.readString(src.resolve("NorthwoodsScreen.java"));
        collect(screen,"(?:slider|toggle|category)\\(\"(\\w+)\"",opt,needed);
        for(String name:List.copyOf(needed)) if(name.startsWith(opt)) needed.add(name+".tooltip");
        collect(screen,"text\\(\"([a-z_.]+)\"",opt,needed);
        // Every reason a rule can return, plus the settings that silence a category.
        String rules=Files.readString(src.resolve("EnvironmentRules.java"));
        for(String method:rules.split("public static ")) if(method.matches("(?s)String \\w+Block\\(.*")) collect(method,"(?:return|\\?|:) \"(\\w+)\"",cmd+"reason.",needed);
        collect(director,"\"none\" : \"(\\w+)\"",cmd+"reason.",needed);
        for(String reason:List.of("disabled","muted","frequency_zero","pond","river","open_ocean","tropical_ocean","frozen","temperate_ocean_shore")) needed.add(cmd+"reason."+reason);
        needed.remove(cmd+"reason.none");
        assertTrue(needed.size()>100,"collected only "+needed.size());
        needed.removeIf(lang::has);
        assertEquals(Set.of(),needed,"missing translations");
    }
    private static void collect(String source,String pattern,String prefix,Set<String> into) {
        var matcher=Pattern.compile(pattern).matcher(source);
        while(matcher.find()) into.add(prefix+matcher.group(1));
    }
}
