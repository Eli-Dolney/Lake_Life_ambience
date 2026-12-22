package com.example.northwoods;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/** Context-aware lake life; Dynamic Surroundings supplies the remaining biome acoustics. */
public final class AmbienceDirector {
    private static SoundEvent dependency(String name) { return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("dsurround",name)); }
    private static final SoundEvent FOREST_DAY=dependency("biome.forest.pine"), MEADOW_DAY=dependency("biome.plains"), BOG_DAY=dependency("biome.bog");
    /** Reselect loop variants every two minutes; wait two seconds before retrying a loop the engine refused. */
    private static final int ROTATE_TICKS=2400, RETRY_TICKS=40;

    /** One looping layer: its sound, and the live level and position that sound reads. */
    private static final class Bed {
        final AtomicReference<Float> volume=new AtomicReference<>(0f);
        final AtomicReference<Vec3> position=new AtomicReference<>(Vec3.ZERO);
        FadingLoopSound sound;
        int started;
    }
    /** A second bird waiting to reply to the first. */
    private record Answer(SoundEvent event, Vec3 at, NorthwoodsConfig.Category category, double range, int due) {}

    private final FireSampler fireSampler=new FireSampler();
    private final Map<String,List<BlockPos>> activeFires=new HashMap<>();
    private final EnvironmentSampler sampler=new EnvironmentSampler();
    private final CallScheduler schedule=new CallScheduler();
    private final Map<String,Bed> beds=new HashMap<>();
    private final List<FadingLoopSound> retiringBeds=new ArrayList<>();
    private final List<SoundInstance> oneShots=new ArrayList<>();
    private Answer answer;
    private SoundInstance audition;
    private net.minecraft.client.multiplayer.ClientLevel activeWorld;
    private int tickCounter, lastLoon=-1, lastRaptor=-1, lastCreak=-1, rainShiftTicks;
    private float outdoorGain=1, previousRain;
    private boolean verificationReloaded;
    private EnvironmentSnapshot snapshot;

    public void clientTick(Minecraft mc) {
        if (mc.level!=activeWorld) { clear(mc); activeWorld=mc.level; }
        if (mc.level==null || mc.player==null || mc.isPaused()) return;
        if (snapshot!=null) outdoorGain=CabinRules.approach(outdoorGain,targetGain());
        if (rainShiftTicks>0) rainShiftTicks--;
        updateFires(mc);
        oneShots.removeIf(s -> !mc.getSoundManager().isActive(s));
        retiringBeds.removeIf(s -> s.isStopped() || !mc.getSoundManager().isActive(s));
        tickCounter++;
        updateAnswer(mc);
        if (tickCounter%10!=0) return;
        boolean first=snapshot==null;
        snapshot=sampler.sample(mc);
        if (snapshot==null) { quiet(false); return; }
        if (first) outdoorGain=targetGain();
        if (!snapshot.overworld() || snapshot.underwater() || snapshot.inCave()) {
            quiet(true);
            if (!snapshot.overworld()) schedule.reset(); else { schedule.tick(10); schedule.interruptAll(10); }
            return;
        }
        if (Math.abs(snapshot.rainLevel()-previousRain)>0.02f) rainShiftTicks=200;
        previousRain=snapshot.rainLevel();
        updateBeds(mc);
        if (tickCounter%20==0) {
            schedule.tick(20); tryOneShots(mc);
            if (Boolean.getBoolean("northwoods.verifyLab")) logLabSample(mc);
        }
    }
    private void clear(Minecraft mc) {
        for (Bed bed : beds.values()) end(mc,bed.sound);
        for (FadingLoopSound sound : retiringBeds) end(mc,sound);
        oneShots.forEach(mc.getSoundManager()::stop);
        stopAudition(mc);
        beds.clear(); retiringBeds.clear(); oneShots.clear(); activeFires.clear(); answer=null;
        schedule.reset(); sampler.reset(); fireSampler.reset();
        snapshot=null; tickCounter=0; outdoorGain=1; lastLoon=-1; lastRaptor=-1; lastCreak=-1; rainShiftTicks=0; previousRain=0;
    }
    /** Fades every outdoor sound; fires belong to real blocks and may keep burning. */
    private void quiet(boolean keepFires) {
        for (String key : beds.keySet().toArray(new String[0])) if (!keepFires || !key.startsWith("fire:")) stopBed(key);
        for (SoundInstance sound : oneShots) fade(sound);
        answer=null;
    }
    private static void fade(SoundInstance sound) {
        if (sound instanceof ResponsiveCallSound call) call.fadeOut();
        else if (sound instanceof MosquitoFlybySound flyby) flyby.fadeOut();
    }
    private void logLabSample(Minecraft mc) {
        NorthwoodsAmbience.LOGGER.info("LAB_SAMPLE pos={} shelter={} enclosure={} opening={} gain={} roofRain={} fires={} layers={} calls={} water={} lake={} ridge={} wind={}",
            mc.player.blockPosition().toShortString(),snapshot.shelter(),snapshot.cover().enclosure(),snapshot.cover().opening(),outdoorGain,
            snapshot.roofExposed()&&snapshot.raining(),activeFires.size(),layers(),countdowns(),snapshot.waterKind(),snapshot.largeLake(),snapshot.ridge(),snapshot.windStrength());
        if (!verificationReloaded && tickCounter>=1350) {
            verificationReloaded=true;
            mc.reloadResourcePacks().thenRun(()->NorthwoodsAmbience.LOGGER.info("LAB_RESOURCE_RELOAD_COMPLETE"));
        }
    }

    public EnvironmentSnapshot snapshot() { return snapshot; }
    public float outdoorGain() { return outdoorGain; }
    /** Layers that are sounding and not on their way out. */
    public List<String> layers() {
        var sounds=Minecraft.getInstance().getSoundManager();
        return beds.entrySet().stream().filter(e -> !e.getValue().sound.isStopping() && sounds.isActive(e.getValue().sound))
            .map(e -> e.getKey().startsWith("fire:") ? "fire" : e.getKey()).sorted().toList();
    }
    /** Seconds until each eligible call, by name. */
    public Map<String,Integer> waits() {
        Map<String,Integer> waits=new TreeMap<>();
        schedule.countdowns().forEach((key,ticks) -> waits.put(key,(ticks+19)/20));
        return waits;
    }
    public int foregroundWait() { return (schedule.foregroundRemaining()+19)/20; }
    public String countdowns() {
        return waits().entrySet().stream().map(e -> e.getKey()+"="+e.getValue()+"s").collect(java.util.stream.Collectors.joining(", "));
    }
    /** Why each call or insect layer is quiet, or "none" when it may play. */
    public Map<String,String> blocks() {
        Map<String,String> blocks=new LinkedHashMap<>();
        if (snapshot==null) return blocks;
        blocks.put("loon",NorthwoodsConfig.LOON.block(snapshot.loonBlock()));
        blocks.put("owl",NorthwoodsConfig.OWL.block(snapshot.owlBlock()));
        blocks.put("frog",NorthwoodsConfig.FROG.block(snapshot.frogBlock()));
        blocks.put("gull",NorthwoodsConfig.GULL.block(snapshot.gullBlock()));
        blocks.put("eagle",NorthwoodsConfig.RAPTOR.block(snapshot.eagleBlock()));
        blocks.put("hawk",NorthwoodsConfig.RAPTOR.block(snapshot.hawkBlock()));
        blocks.put("crickets",NorthwoodsConfig.CRICKETS.block(snapshot.cricketBlock()));
        blocks.put("mosquito",NorthwoodsConfig.MOSQUITO.block(snapshot.mosquitoBlock()));
        blocks.put("creak",NorthwoodsConfig.CREAKS.block(creakEligible() ? "none" : "no_wooden_building"));
        return blocks;
    }
    /** Plays one recording for the listener, outside the world mix, replacing any earlier audition. */
    public boolean playAudition(Minecraft mc, SoundEvent event, float volume) {
        stopAudition(mc);
        if (volume<=0 || !audible(mc,SoundSource.AMBIENT)) return false;
        audition=new SimpleSoundInstance(event.getLocation(),SoundSource.AMBIENT,Math.min(1,volume),1,
            SoundInstance.createUnseededRandom(),false,0,SoundInstance.Attenuation.NONE,0,0,0,true);
        mc.getSoundManager().play(audition);
        return true;
    }
    public void stopAudition(Minecraft mc) {
        if (audition!=null) mc.getSoundManager().stop(audition);
        audition=null;
    }

    private static float master() { return NorthwoodsConfig.MASTER_VOLUME.get().floatValue(); }
    private float gain(NorthwoodsConfig.Category c) { return master()*outdoorGain*c.level(); }
    private float targetGain() {
        var cover=snapshot.cover();
        return CabinRules.outdoorGain(snapshot.underRoof(),cover.enclosure(),cover.opening(),NorthwoodsConfig.CABIN_MUFFLE.get().floatValue());
    }
    /** The engine drops, and then forgets how to restart, anything playing under a slider at zero. */
    private static boolean audible(Minecraft mc, SoundSource source) {
        return mc.options.getSoundSourceVolume(SoundSource.MASTER)>0 && mc.options.getSoundSourceVolume(source)>0;
    }

    private void updateBeds(Minecraft mc) {
        Vec3 player=snapshot.playerPos();
        boolean shoreWaves=NorthwoodsConfig.WAVES.on() && EnvironmentRules.waves(snapshot.waterKind(),
            snapshot.nearestShore()!=null,snapshot.shoreDistance(),snapshot.snowy(),NorthwoodsConfig.OCEAN_AS_LAKE.get());
        Vec3 shore=snapshot.nearestShore()==null ? player : Vec3.atCenterOf(snapshot.nearestShore());
        float shoreGain=EnvironmentRules.distanceGain(snapshot.shoreDistance(),32);
        float water=gain(NorthwoodsConfig.WAVES)*EnvironmentRules.waveWeatherGain(snapshot.rainLevel(),snapshot.windStrength());
        maintainBed(mc,"waves",ModSounds.SHORE_WAVES.get(),shoreWaves,
            water*shoreGain*(snapshot.waterKind()==EnvironmentRules.WaterKind.POND ? 0.5f : 1f),shore,0.006f,true);
        // Out on open water the shore is silent, but the hull is not.
        boolean afloat=NorthwoodsConfig.WAVES.on() && NorthwoodsConfig.BOAT_WATER.get() && !snapshot.snowy()
            && mc.player.getVehicle() instanceof Boat boat && mc.level.getFluidState(BlockPos.containing(boat.position())).is(FluidTags.WATER);
        double speed=afloat ? mc.player.getVehicle().getDeltaMovement().horizontalDistance() : 0;
        maintainBed(mc,"hull",ModSounds.SHORE_WAVES.get(),afloat,
            water*EnvironmentRules.hullGain(speed)*(shoreWaves ? 1-0.6f*shoreGain : 1),player.add(0.8,-0.4,0.6),0.006f,true);
        boolean storm=NorthwoodsConfig.STORM_ENABLED.get() && EnvironmentRules.storm(snapshot.rainLevel(),snapshot.thunderLevel())
            && !snapshot.underRoof();
        maintainBed(mc,"storm",ModSounds.RAIN_STORM.get(),storm,
            master()*NorthwoodsConfig.STORM_VOLUME.get().floatValue()*0.35f*snapshot.rainLevel(),player.add(0,4,0),0.008f,false);
        boolean roof=NorthwoodsConfig.STORM_ENABLED.get() && snapshot.raining() && snapshot.underRoof() && snapshot.roofExposed();
        maintainBed(mc,"roof",ModSounds.RAIN_ROOF.get(),roof,
            master()*NorthwoodsConfig.ROOF_VOLUME.get().floatValue()*snapshot.rainLevel()*snapshot.roofRain()
                *(snapshot.shelter()==EnvironmentRules.Shelter.OPEN_SHELTER ? 0.7f : 1),
            snapshot.cover().roof()==null ? player.add(0,3,0) : Vec3.atCenterOf(snapshot.cover().roof()),0.008f,false);
        var biome=mc.level.getBiome(mc.player.blockPosition());
        String biomeId=biome.unwrapKey().map(k->k.location().getPath()).orElse("");
        boolean dayBed=NorthwoodsConfig.DAY_BEDS.on() && !snapshot.raining() && !snapshot.snowy() && !snapshot.night()
            && !biome.is(BiomeTags.IS_JUNGLE) && !biomeId.contains("savanna") && !biomeId.contains("dark_forest")
            && biome.value().getBaseTemperature()<1.5f;
        boolean forest=dayBed && snapshot.wooded() && !snapshot.swamp() && !snapshot.mountain();
        boolean bog=dayBed && snapshot.swamp();
        boolean meadow=dayBed && !forest && !bog && !snapshot.mountain() && biome.is(BiomeTags.IS_OVERWORLD)
            && (biomeId.contains("plains") || biomeId.equals("meadow"));
        float day=gain(NorthwoodsConfig.DAY_BEDS);
        maintainBed(mc,"forest_day",FOREST_DAY,forest,day*0.18f,player,0.005f,false);
        maintainBed(mc,"meadow_day",MEADOW_DAY,meadow,day*0.15f,player,0.005f,false);
        maintainBed(mc,"bog_day",BOG_DAY,bog,day*0.18f,player,0.005f,false);
        float wind=snapshot.windStrength();
        boolean windy=NorthwoodsConfig.WIND.on() && wind>0, foliage=snapshot.wooded() && !snapshot.ridge();
        // One recording each, so there is no other variant to rotate to.
        maintainBed(mc,"breeze",ModSounds.WIND_BREEZE.get(),windy && !foliage,gain(NorthwoodsConfig.WIND)*wind,player.add(5,2,2),0.003f,false);
        maintainBed(mc,"foliage",ModSounds.WIND_FOLIAGE.get(),windy && foliage,gain(NorthwoodsConfig.WIND)*wind,player.add(4,4,-3),0.003f,false);
        Vec3 cover=snapshot.vegetationSource()==null ? player.add(6,0,-4) : Vec3.atCenterOf(snapshot.vegetationSource());
        maintainBed(mc,"crickets",ModSounds.CRICKETS.get(),NorthwoodsConfig.CRICKETS.on() && snapshot.cricketBlock().equals("none"),
            gain(NorthwoodsConfig.CRICKETS)*(snapshot.night() ? 1 : 0.65f),cover,0.005f,true);
    }

    private void tryOneShots(Minecraft mc) {
        ThreadLocalRandom rng=ThreadLocalRandom.current();
        var loon=NorthwoodsConfig.LOON;
        if (schedule.ready("loon",loon.on() && snapshot.farWater()!=null && snapshot.loonBlock().equals("none"),20,
                () -> delay(10,25,loon.rate(),5),true)) {
            play(mc,pickLoon(rng),above(snapshot.farWater(),0.5),loon,130);
            if (snapshot.answerWater()!=null)
                maybeAnswer(rng,ModSounds.LOON_WAIL.get(),above(snapshot.answerWater(),0.5),loon,130,EnvironmentRules.answerChance(false,snapshot.loonPreferred()));
            schedule.played("loon",snapshot.loonPreferred() ? delay(25,60,loon.rate(),20) : delay(45,90,loon.rate(),20),400);
        }
        var owl=NorthwoodsConfig.OWL;
        if (schedule.ready("owl",owl.on() && snapshot.owlBlock().equals("none"),20,() -> delay(25,60,owl.rate(),20),true)) {
            // Horned owls keep to the woods; barred owls also call from bogs.
            SoundEvent voice=snapshot.wooded() && rng.nextInt(5)==0 ? ModSounds.OWL_HORNED.get() : ModSounds.OWL_BARRED.get();
            double angle=rng.nextDouble(Math.PI*2);
            play(mc,voice,perch(angle,rng.nextDouble(22,38)),owl,90);
            maybeAnswer(rng,voice,perch(angle+Math.PI*rng.nextDouble(0.5,1.5),rng.nextDouble(42,58)),owl,90,EnvironmentRules.answerChance(true,true));
            schedule.played("owl",delay(70,160,owl.rate(),25),400);
        }
        var frog=NorthwoodsConfig.FROG;
        if (schedule.ready("frog",frog.on() && snapshot.frogBlock().equals("none"),20,() -> delay(15,30,frog.rate(),16),true)) {
            play(mc,rng.nextBoolean() ? ModSounds.FROG_PEEPER.get() : ModSounds.FROG_CROAK.get(),Vec3.atCenterOf(snapshot.nearestShore()),frog,40);
            schedule.played("frog",delay(20,50,frog.rate(),16),400);
        }
        var gull=NorthwoodsConfig.GULL;
        if (schedule.ready("gull",gull.on() && snapshot.gullBlock().equals("none"),20,() -> delay(20,45,gull.rate(),12),true)) {
            play(mc,ModSounds.GULL.get(),above(snapshot.lakeShore(),8),gull,100);
            schedule.played("gull",delay(60,120,gull.rate(),20),400);
        }
        var raptor=NorthwoodsConfig.RAPTOR;
        boolean eagle=snapshot.eagleBlock().equals("none"), hawk=snapshot.hawkBlock().equals("none");
        if (schedule.ready("raptor",raptor.on() && (eagle || hawk),20,() -> delay(30,75,raptor.rate(),20),true)) {
            boolean chooseEagle=eagle && (!hawk || lastRaptor!=0);
            lastRaptor=chooseEagle ? 0 : 1;
            Vec3 at=chooseEagle && snapshot.farWater()!=null ? above(snapshot.farWater(),14) : snapshot.playerPos().add(18,18,-10);
            play(mc,chooseEagle ? ModSounds.EAGLE.get() : ModSounds.HAWK.get(),at,raptor,130);
            schedule.played("raptor",delay(90,180,raptor.rate(),20),400);
        }
        var creak=NorthwoodsConfig.CREAKS;
        double creakRate=creak.rate()*(1+0.25*snapshot.windStrength()+(rainShiftTicks>0 ? 0.15:0));
        if (schedule.ready("creak",creak.on() && creakEligible(),20,() -> delay(120,240,creakRate,90),true)) {
            int choice=rng.nextInt(lastCreak<0 ? 3 : 2); if (lastCreak>=0 && choice>=lastCreak) choice++;
            lastCreak=choice;
            List<BlockPos> sources=snapshot.cover().wood();
            playResponsive(mc,ModSounds.WOOD_CREAK.get(),Vec3.atCenterOf(sources.get(rng.nextInt(sources.size()))),creak,16,false,
                ResourceLocation.fromNamespaceAndPath(NorthwoodsAmbience.ID,"wood_creak/"+(choice+1)),1);
            schedule.played("creak",delay(120,240,creakRate,90),400);
        }
        var mosquito=NorthwoodsConfig.MOSQUITO;
        boolean biting=mosquito.on() && snapshot.mosquitoBlock().equals("none");
        if (schedule.ready("mosquito",biting,20,() -> delay(150,300,mosquito.rate(),60),false)) {
            Vec3 last=snapshot.playerPos();
            start(mc,new MosquitoFlybySound(ModSounds.MOSQUITO.get(),() -> mosquito.on() ? gain(mosquito) : 0f,rng.nextDouble(Math.PI*2),
                () -> mc.player==null ? last : mc.player.getEyePosition()));
            schedule.played("mosquito",delay(150,300,mosquito.rate(),60),0);
        }
        if (!biting) for (SoundInstance sound : oneShots) if (sound instanceof MosquitoFlybySound) fade(sound);
    }
    private static Vec3 above(BlockPos p, double height) { return Vec3.atCenterOf(p).add(0,height,0); }
    private Vec3 perch(double angle, double distance) {
        return snapshot.playerPos().add(Math.cos(angle)*distance,9,Math.sin(angle)*distance);
    }
    private void maybeAnswer(ThreadLocalRandom rng, SoundEvent event, Vec3 at, NorthwoodsConfig.Category category, double range, float chance) {
        if (NorthwoodsConfig.ANSWERS.get() && rng.nextFloat()<chance)
            answer=new Answer(event,at,category,range,tickCounter+rng.nextInt(120,201));
    }
    private void updateAnswer(Minecraft mc) {
        if (answer==null || tickCounter<answer.due() || snapshot==null) return;
        Answer reply=answer; answer=null;
        String block=reply.category()==NorthwoodsConfig.OWL ? snapshot.owlBlock() : snapshot.loonBlock();
        if (!NorthwoodsConfig.ANSWERS.get() || !reply.category().on() || !block.equals("none")) return;
        // Slightly lower, so the reply is not the same voice even when the recording repeats.
        playResponsive(mc,reply.event(),reply.at(),reply.category(),reply.range(),true,null,0.95f);
    }
    private boolean creakEligible() {
        return snapshot!=null && CabinRules.creaks(snapshot.underRoof(),snapshot.cover().wood().size(),snapshot.underwater(),snapshot.inCave());
    }
    private void play(Minecraft mc, SoundEvent event, Vec3 at, NorthwoodsConfig.Category category, double range) {
        playResponsive(mc,event,at,category,range,true,null,1);
    }
    private void playResponsive(Minecraft mc, SoundEvent event, Vec3 at, NorthwoodsConfig.Category category, double range,
            boolean outdoors, ResourceLocation clip, float pitch) {
        Supplier<Float> gain=() -> mc.player==null || !category.enabled().get() ? 0f
            : master()*category.level()*(outdoors ? outdoorGain : 1)*EnvironmentRules.distanceGain(mc.player.position().distanceTo(at),range);
        start(mc,new ResponsiveCallSound(event,at,gain,clip,pitch));
    }
    private void start(Minecraft mc, SoundInstance sound) {
        if (!audible(mc,sound.getSource())) return;
        oneShots.add(sound); mc.getSoundManager().play(sound);
    }

    private void updateFires(Minecraft mc) {
        Set<String> wanted=new HashSet<>(); activeFires.clear();
        if (NorthwoodsConfig.FIRE.on() && !mc.player.isUnderWater()) for (var group : fireSampler.tick(mc.level,mc.player.blockPosition())) {
            BlockPos anchor=group.getFirst(); String key="fire:"+anchor.asLong(); wanted.add(key);
            double distance=group.stream().mapToDouble(p->mc.player.position().distanceTo(Vec3.atCenterOf(p))).min().orElse(16);
            // Fire is local to a real block, so do not apply the outdoor-cabin gain to it.
            maintainBed(mc,key,ModSounds.FIRE_COZY.get(),true,
                master()*NorthwoodsConfig.FIRE.level()*EnvironmentRules.distanceGain(distance,16),Vec3.atCenterOf(anchor),0.015f,false);
            Bed bed=beds.get(key);
            if (bed!=null && !bed.sound.isStopping() && mc.getSoundManager().isActive(bed.sound) && bed.sound.audibleVolume()>0.001f)
                activeFires.put(key,group);
        }
        for (String key : beds.keySet().toArray(new String[0])) if (key.startsWith("fire:") && !wanted.contains(key)) stopBed(key);
    }
    public Collection<List<BlockPos>> fires() { return activeFires.values(); }
    public void filterFire(PlaySoundEvent event) {
        SoundInstance sound=event.getSound();
        if (sound==null || !sound.getLocation().getNamespace().equals("minecraft") || !FireSampler.REPLACED.contains(sound.getLocation().getPath())) return;
        Minecraft mc=Minecraft.getInstance();
        if (mc.level==null || !NorthwoodsConfig.FIRE.on()) return;
        Vec3 at=new Vec3(sound.getX(),sound.getY(),sound.getZ());
        if (activeFires.values().stream().flatMap(List::stream)
                .anyMatch(p->at.distanceToSqr(Vec3.atCenterOf(p))<=2.25 && FireSampler.lit(mc.level,p))) event.setSound(null);
    }
    private static int delay(int min, int max, double frequency, int floor) {
        return EnvironmentRules.delayTicks(ThreadLocalRandom.current().nextInt(min,max+1),frequency,floor);
    }
    private SoundEvent pickLoon(ThreadLocalRandom rng) {
        float r=rng.nextFloat(); int choice=r<0.78f ? 0 : r<0.94f ? 1 : 2;
        if (choice==lastLoon && choice!=0) choice=0;
        lastLoon=choice;
        return choice==0 ? ModSounds.LOON_WAIL.get() : choice==1 ? ModSounds.LOON_TREMOLO.get() : ModSounds.LOON_YODEL.get();
    }

    private void maintainBed(Minecraft mc, String key, SoundEvent event, boolean wanted, float volume, Vec3 position, float fadeSpeed, boolean rotate) {
        SoundSource source=key.startsWith("fire:") ? SoundSource.BLOCKS : SoundSource.AMBIENT;
        if (!audible(mc,source)) { Bed muted=beds.remove(key); if (muted!=null) end(mc,muted.sound); return; }
        if (!wanted || volume<=0.001f) { stopBed(key); return; }
        Bed bed=beds.computeIfAbsent(key,k -> new Bed());
        bed.volume.set(Math.min(1,volume)); bed.position.set(position);
        if (bed.sound!=null) {
            int age=tickCounter-bed.started;
            boolean running=!bed.sound.isStopped() && mc.getSoundManager().isActive(bed.sound);
            // Without the pause, a refused loop was retried (and subtitled) up to twenty times a second.
            if (!running && !bed.sound.isStopped() && age<RETRY_TICKS) return;
            if (running && !(rotate && age>=ROTATE_TICKS)) { bed.sound.resume(); return; }
            if (running) { bed.sound.requestStop(); retiringBeds.add(bed.sound); }
        }
        bed.sound=new FadingLoopSound(event,source,bed.volume::get,bed.position::get,fadeSpeed);
        bed.started=tickCounter;
        mc.getSoundManager().play(bed.sound);
    }
    private void stopBed(String key) {
        Bed bed=beds.get(key);
        if (bed==null) return;
        bed.sound.requestStop();
        if (bed.sound.isStopped() || !Minecraft.getInstance().getSoundManager().isActive(bed.sound)) beds.remove(key);
    }
    private static void end(Minecraft mc, FadingLoopSound sound) { sound.halt(); mc.getSoundManager().stop(sound); }
}
