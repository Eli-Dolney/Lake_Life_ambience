package com.example.northwoods;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** In-game settings: every config value with a readable label, applied live, plus a button to hear each sound. */
public final class NorthwoodsScreen extends OptionsSubScreen {
    private static final String KEY = "options.northwoodsambience.";
    private final List<ModConfigSpec.ConfigValue<?>> shown = new ArrayList<>();
    private boolean changed;

    public NorthwoodsScreen(Screen parent) {
        super(parent, Minecraft.getInstance().options, text("title"));
    }

    @Override
    protected void addOptions() {
        shown.clear();
        list.addSmall(slider("master", NorthwoodsConfig.MASTER_VOLUME, 1), slider("muffle", NorthwoodsConfig.CABIN_MUFFLE, 1));
        list.addSmall(toggle("ocean", NorthwoodsConfig.OCEAN_AS_LAKE), toggle("answers", NorthwoodsConfig.ANSWERS));
        category("loon", NorthwoodsConfig.LOON, ModSounds.LOON_WAIL);
        category("owl", NorthwoodsConfig.OWL, ModSounds.OWL_BARRED);
        category("frog", NorthwoodsConfig.FROG, ModSounds.FROG_PEEPER);
        category("gull", NorthwoodsConfig.GULL, ModSounds.GULL);
        category("raptor", NorthwoodsConfig.RAPTOR, ModSounds.EAGLE);
        category("crickets", NorthwoodsConfig.CRICKETS, ModSounds.CRICKETS);
        category("mosquito", NorthwoodsConfig.MOSQUITO, ModSounds.MOSQUITO);
        category("waves", NorthwoodsConfig.WAVES, ModSounds.SHORE_WAVES, toggle("boat", NorthwoodsConfig.BOAT_WATER));
        category("wind", NorthwoodsConfig.WIND, ModSounds.WIND_FOLIAGE);
        category("day", NorthwoodsConfig.DAY_BEDS, null);
        list.addSmall(toggle("storm", NorthwoodsConfig.STORM_ENABLED), listen("storm", ModSounds.RAIN_ROOF, NorthwoodsConfig.ROOF_VOLUME));
        list.addSmall(slider("storm_volume", NorthwoodsConfig.STORM_VOLUME, 1), slider("roof_volume", NorthwoodsConfig.ROOF_VOLUME, 1));
        category("fire", NorthwoodsConfig.FIRE, ModSounds.FIRE_COZY);
        category("creak", NorthwoodsConfig.CREAKS, ModSounds.WOOD_CREAK);
    }
    private void category(String name, NorthwoodsConfig.Category category, Supplier<SoundEvent> sample) {
        category(name, category, sample, category.frequency() == null ? null : slider("frequency", category.frequency(), 3, text(name)));
    }
    private void category(String name, NorthwoodsConfig.Category category, Supplier<SoundEvent> sample, AbstractWidget extra) {
        AbstractWidget on = toggle(name, category.enabled()), volume = slider("volume", category.volume(), 1, text(name));
        if (sample == null) { list.addSmall(on, volume); return; }
        list.addSmall(on, listen(name, sample, category.volume()));
        list.addSmall(volume, extra);
    }

    private AbstractWidget toggle(String name, ModConfigSpec.BooleanValue value) {
        shown.add(value);
        return CycleButton.onOffBuilder(value.get()).withTooltip(on -> Tooltip.create(text(name + ".tooltip")))
            .create(0, 0, 150, 20, text(name), (button, on) -> store(value, on));
    }
    private AbstractWidget slider(String name, ModConfigSpec.DoubleValue value, double max) { return slider(name, value, max, null); }
    /** The owner names the sound for the narrator, since the visible label is only "Volume" or "How Often". */
    private AbstractWidget slider(String name, ModConfigSpec.DoubleValue value, double max, Component owner) {
        shown.add(value);
        AbstractWidget slider = new ValueSlider(name, value, max, owner);
        slider.setTooltip(Tooltip.create(text(name + ".tooltip")));
        return slider;
    }
    private AbstractWidget listen(String name, Supplier<SoundEvent> sound, ModConfigSpec.DoubleValue volume) {
        return Button.builder(text("listen"), button -> NorthwoodsAmbience.DIRECTOR.playAudition(minecraft, sound.get(),
                (float) (NorthwoodsConfig.MASTER_VOLUME.get() * volume.get())))
            .tooltip(Tooltip.create(text("listen.tooltip"))).createNarration(ignored -> text("listen.narration", text(name))).size(150, 20).build();
    }
    private <T> void store(ModConfigSpec.ConfigValue<T> value, T now) {
        if (now.equals(value.get())) return;
        value.set(now); changed = true;
    }
    private final class ValueSlider extends AbstractSliderButton {
        private final String name;
        private final ModConfigSpec.DoubleValue value;
        private final double max;
        private final Component owner;
        ValueSlider(String name, ModConfigSpec.DoubleValue value, double max, Component owner) {
            super(0, 0, 150, 20, Component.empty(), value.get() / max);
            this.name = name; this.value = value; this.max = max; this.owner = owner;
            updateMessage();
        }
        private double selected() { return Math.round(this.value() * max * 100) / 100d; }
        private double value() { return super.value; }
        @Override protected void updateMessage() {
            setMessage(CommonComponents.optionNameValue(text(name), selected() <= 0 ? CommonComponents.OPTION_OFF
                : Component.literal(Math.round(selected() * 100) + "%")));
        }
        @Override protected MutableComponent createNarrationMessage() {
            return owner == null ? super.createNarrationMessage()
                : Component.translatable("gui.narrate.slider", CommonComponents.joinForNarration(owner, getMessage()));
        }
        @Override protected void applyValue() { store(value, selected()); }
    }

    @Override
    protected void addFooter() {
        LinearLayout buttons = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        buttons.addChild(Button.builder(text("reset"), button -> {
            for (var value : shown) reset(value);
            rebuildWidgets();
        }).tooltip(Tooltip.create(text("reset.tooltip"))).width(150).build());
        buttons.addChild(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).width(150).build());
    }
    private <T> void reset(ModConfigSpec.ConfigValue<T> value) { store(value, value.getDefault()); }

    @Override
    public void removed() {
        NorthwoodsAmbience.DIRECTOR.stopAudition(minecraft);
        if (changed) NorthwoodsConfig.SPEC.save();
        changed = false;
    }
    private static MutableComponent text(String key, Object... args) { return Component.translatable(KEY + key, args); }
}
