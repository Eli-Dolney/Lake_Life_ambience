package com.example.northwoods;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** {@code /northwoods}: a readable status, raw diagnostics, auditions and the settings screen. */
public final class AmbienceCommands {
    private static final String KEY = "commands.northwoodsambience.";
    private AmbienceCommands() {}

    public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("northwoods")
            .executes(ctx -> status(ctx.getSource()))
            .then(Commands.literal("status").executes(ctx -> status(ctx.getSource())))
            .then(Commands.literal("debug").executes(ctx -> debug(ctx.getSource())))
            .then(Commands.literal("settings").executes(ctx -> {
                Minecraft mc = Minecraft.getInstance();
                // Chat closes itself after a command, so open the screen on the next task.
                mc.tell(() -> mc.setScreen(new NorthwoodsScreen(null)));
                return 1;
            }))
            .then(Commands.literal("stop").executes(ctx -> {
                NorthwoodsAmbience.DIRECTOR.stopAudition(Minecraft.getInstance());
                say(ctx.getSource(), text("stopped"));
                return 1;
            }))
            .then(Commands.literal("play")
                .then(Commands.argument("sound", StringArgumentType.word())
                    .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(ModSounds.names(), builder))
                    .executes(ctx -> play(ctx.getSource(), StringArgumentType.getString(ctx, "sound"))))));
    }

    private static int play(CommandSourceStack source, String name) {
        SoundEvent sound = ModSounds.byName(name);
        if (sound == null) {
            source.sendFailure(text("unknown_sound", name, String.join(", ", ModSounds.names())));
            return 0;
        }
        if (!NorthwoodsAmbience.DIRECTOR.playAudition(Minecraft.getInstance(), sound, 1)) {
            source.sendFailure(text("slider_off"));
            return 0;
        }
        say(source, text("playing", name));
        return 1;
    }

    private static int status(CommandSourceStack source) {
        AmbienceDirector director = NorthwoodsAmbience.DIRECTOR;
        EnvironmentSnapshot snap = director.snapshot();
        if (snap == null) {
            source.sendFailure(text("no_snapshot"));
            return 0;
        }
        say(source, text("title").withStyle(ChatFormatting.AQUA));
        var cover = snap.cover();
        MutableComponent place = text("shelter." + snap.shelter().name().toLowerCase(Locale.ROOT));
        if (snap.underwater()) place = text("shelter.underwater");
        else if (snap.underRoof()) {
            place.append(text("outdoors_at", Math.round(director.outdoorGain() * 100)));
            if (cover.opening() > 0) place.append(text("opening." + cover.openingDirection()));
        }
        line(source, "place", place);
        MutableComponent water = text("water." + snap.waterKind().name().toLowerCase(Locale.ROOT));
        if (Double.isFinite(snap.shoreDistance())) water.append(text("shore", Math.round(snap.shoreDistance())));
        line(source, "water", water);
        line(source, "wind", text(snap.ridge() ? "wind.ridge" : "wind.level", Math.round(snap.windStrength() * 100)));
        List<Component> layers = new ArrayList<>();
        director.layers().stream().distinct().forEach(layer -> layers.add(text("layer." + layer)));
        line(source, "playing_now", layers.isEmpty() ? text("nothing") : ComponentUtils.formatList(layers, Component.literal(", ")));
        List<Component> waits = new ArrayList<>();
        director.waits().forEach((call, seconds) -> waits.add(seconds > 0 ? text("wait", text("call." + call), seconds)
            : text("ready", text("call." + call), director.foregroundWait())));
        line(source, "next_calls", waits.isEmpty() ? text("nothing") : ComponentUtils.formatList(waits, Component.literal(", ")));
        List<Component> quiet = new ArrayList<>();
        director.blocks().forEach((call, reason) -> {
            if (!reason.equals("none")) quiet.add(text("quiet_entry", text("call." + call), text("reason." + reason)));
        });
        if (!quiet.isEmpty()) line(source, "quiet", ComponentUtils.formatList(quiet, Component.literal(", ")));
        return 1;
    }

    /** Untranslated values for bug reports. */
    private static int debug(CommandSourceStack source) {
        AmbienceDirector director = NorthwoodsAmbience.DIRECTOR;
        EnvironmentSnapshot snap = director.snapshot();
        if (snap == null) {
            source.sendFailure(text("no_snapshot"));
            return 0;
        }
        var cover = snap.cover();
        for (String raw : List.of(
            "water=" + snap.waterKind() + " lakeReason=" + snap.lakeReason() + " oceanAsLake=" + NorthwoodsConfig.OCEAN_AS_LAKE.get()
                + " columns=" + snap.waterColumns() + " shoreDistance=" + (Double.isFinite(snap.shoreDistance()) ? number(snap.shoreDistance()) : "none")
                + " sampleAgeTicks=" + snap.lakeSampleAgeTicks(),
            "shelter=" + snap.shelter() + " enclosure=" + number(cover.enclosure()) + " opening=" + cover.openingDirection()
                + " strength=" + number(cover.opening()) + " outdoorGain=" + number(director.outdoorGain())
                + " roof=" + (cover.roof() == null ? "none" : cover.roof().toShortString()) + " roofRain=" + number(snap.roofRain()),
            "sky=" + snap.canSeeSky() + " mountain=" + snap.mountain() + " ridge=" + snap.ridge() + " exposure=" + number(snap.exposure())
                + " wind=" + number(snap.windStrength()) + " grass=" + snap.grassyCover() + " rain=" + number(snap.rainLevel())
                + " thunder=" + number(snap.thunderLevel()) + " time=" + snap.dayTime(),
            "layers=" + director.layers() + " fires=" + director.fires().stream().map(g -> g.getFirst().toShortString() + " (" + g.size() + ")").toList(),
            "blocked=" + director.blocks(),
            "timers=" + director.waits() + " foregroundWait=" + director.foregroundWait() + "s master=" + NorthwoodsConfig.MASTER_VOLUME.get()))
            say(source, Component.literal(raw).withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private static String number(double value) { return String.format(Locale.ROOT, "%.2f", value); }
    private static MutableComponent text(String key, Object... args) { return Component.translatable(KEY + key, args); }
    private static void line(CommandSourceStack source, String label, Component value) {
        say(source, text("line", text("label." + label).withStyle(ChatFormatting.GRAY), value));
    }
    private static void say(CommandSourceStack source, Component message) { source.sendSuccess(() -> message, false); }
}
