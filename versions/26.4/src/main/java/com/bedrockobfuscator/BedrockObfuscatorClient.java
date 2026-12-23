package com.bedrockobfuscator;

import com.bedrockobfuscator.config.Configs;
import com.bedrockobfuscator.config.FillBlockFilter;
import com.bedrockobfuscator.gui.ConfigScreen;
import com.bedrockobfuscator.hud.HudFeedback;
import com.bedrockobfuscator.init.BedrockObfInitHandler;
import com.bedrockobfuscator.render.OverlapTracker;
import com.bedrockobfuscator.render.RenderState;
import com.bedrockobfuscator.render.RerenderHelper;
import com.mojang.blaze3d.platform.InputConstants;
import fi.dy.masa.malilib.event.InitializationHandler;
import fi.dy.masa.malilib.gui.GuiBase;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;

import java.util.Arrays;

/**
 * Client entry point. Registers the MaLiLib init handler, two vanilla
 * Controls-menu keybinds (unbound by default, a layout-friendly place to bind),
 * and the per-tick loop that keeps {@link RenderState} in sync with the config
 * and the player's position. The mod's own settings GUI carries the same two
 * actions as chord-capable hotkeys.
 */
public class BedrockObfuscatorClient implements ClientModInitializer {

    private static KeyMapping toggleKey;
    private static KeyMapping guiKey;
    private static KeyMapping toggleUndergroundKey;

    private static String lastFill = null;
    private static long[] lastOverlap = new long[0];
    private static boolean overlapActive = false;
    private static int overlapMessageTimer = 0;
    private static boolean lastOverworld = false;
    private static int hookCheckTimer = 0;

    private static boolean lastHideOres = false;
    private static boolean lastHideStoneVariants = false;
    private static int lastUndergroundMinY = -64;
    private static int lastUndergroundMaxY = 80;

    @Override
    public void onInitializeClient() {
        // MaLiLib calls registerModHandlers once it is itself initialised; that
        // is where the (chord-capable) hotkeys and config persistence get wired.
        InitializationHandler.getInstance().registerInitializationHandler(new BedrockObfInitHandler());

        // Vanilla Controls-menu keybinds, unbound by default. They mirror the two
        // GUI hotkeys and give a familiar, layout-aware place to bind a key that
        // works on non-QWERTY layouts.
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.parse(Reference.MOD_ID + ":main"));
        toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bedrockobfuscator.toggle",
                InputConstants.UNKNOWN.getValue(),
                category));
        guiKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bedrockobfuscator.open_gui",
                InputConstants.UNKNOWN.getValue(),
                category));
        toggleUndergroundKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bedrockobfuscator.toggle_underground",
                InputConstants.UNKNOWN.getValue(),
                category));

        ClientTickEvents.END_CLIENT_TICK.register(this::onEndClientTick);
    }

    /** Seed the worker-thread-visible state from the loaded config, at startup. */
    public static void applyConfigToRenderState() {
        RenderState.enabled = Configs.ENABLED.getBooleanValue();
        // Left on since last time: check the render hook as if just turned on.
        hookCheckTimer = RenderState.enabled ? 60 : 0;
        lastFill = Configs.FILL_BLOCK.getStringValue();
        RenderState.fillState = FillBlockFilter.resolve(lastFill);

        lastHideOres = Configs.HIDE_ORES.getBooleanValue();
        lastHideStoneVariants = Configs.HIDE_STONE_VARIANTS.getBooleanValue();
        lastUndergroundMinY = Configs.UNDERGROUND_MIN_Y.getIntegerValue();
        lastUndergroundMaxY = Configs.UNDERGROUND_MAX_Y.getIntegerValue();
        RenderState.hideOres = lastHideOres;
        RenderState.hideStoneVariants = lastHideStoneVariants;
        RenderState.undergroundMinY = lastUndergroundMinY;
        RenderState.undergroundMaxY = lastUndergroundMaxY;
    }

    private void onEndClientTick(Minecraft mc) {
        if (toggleKey != null) {
            while (toggleKey.consumeClick()) {
                Configs.ENABLED.toggleBooleanValue();
            }
        }
        if (guiKey != null) {
            while (guiKey.consumeClick()) {
                GuiBase.openGui(new ConfigScreen(null));
            }
        }
        if (toggleUndergroundKey != null) {
            while (toggleUndergroundKey.consumeClick()) {
                boolean newState = !(Configs.HIDE_ORES.getBooleanValue()
                        || Configs.HIDE_STONE_VARIANTS.getBooleanValue());
                Configs.HIDE_ORES.setBooleanValue(newState);
                Configs.HIDE_STONE_VARIANTS.setBooleanValue(newState);
            }
        }

        reconcileConfig(mc);
        updateDimensionAndOverlap(mc);
    }

    /** Catch config changes from any source (hotkey, GUI, text field). */
    private void reconcileConfig(Minecraft mc) {
        boolean enabled = Configs.ENABLED.getBooleanValue();
        if (enabled != RenderState.enabled) {
            RenderState.enabled = enabled;
            RerenderHelper.rerenderAll(mc);
            HudFeedback.toggle(mc, enabled);
            Configs.INSTANCE.save();
            // Arm the render-hook self-check whenever we turn on.
            if (enabled) {
                RenderState.hookRan = false;
                hookCheckTimer = 60;
            } else {
                hookCheckTimer = 0;
            }
        }

        // If we turned on but the mixin never processed a block, tell the user
        // rather than leaving them puzzled by unchanged bedrock. We only start
        // the countdown once the player is actually down at bedrock depth in the
        // Overworld: that is the only time we can be sure the target sections are
        // being meshed around us. Toggling on up at the surface leaves the Y=-4
        // sections culled and un-remeshed, which would otherwise false-alarm.
        if (hookCheckTimer > 0 && RenderState.enabled && !RenderState.hookRan) {
            LocalPlayer probe = mc.player;
            boolean atBedrockDepth = probe != null
                    && mc.level != null
                    && isOverworld(mc.level)
                    && probe.getY() <= RenderState.MAX_Y + 8
                    // Just joined: nothing is drawn before the chunk is here.
                    && mc.level.getChunkSource().hasChunk(probe.getBlockX() >> 4, probe.getBlockZ() >> 4);
            if (atBedrockDepth) {
                hookCheckTimer--;
                if (hookCheckTimer == 0) {
                    HudFeedback.hookMissing(mc);
                }
            }
        }

        String fill = Configs.FILL_BLOCK.getStringValue();
        if (lastFill == null || !lastFill.equals(fill)) {
            lastFill = fill;
            RenderState.fillState = FillBlockFilter.resolve(fill);
            if (RenderState.enabled) {
                RerenderHelper.rerenderAll(mc);
            }
            Configs.INSTANCE.save();
        }

        boolean hideOres = Configs.HIDE_ORES.getBooleanValue();
        boolean hideStoneVariants = Configs.HIDE_STONE_VARIANTS.getBooleanValue();
        int undergroundMinY = Configs.UNDERGROUND_MIN_Y.getIntegerValue();
        int undergroundMaxY = Configs.UNDERGROUND_MAX_Y.getIntegerValue();
        boolean undergroundChanged = hideOres != lastHideOres
                || hideStoneVariants != lastHideStoneVariants
                || undergroundMinY != lastUndergroundMinY
                || undergroundMaxY != lastUndergroundMaxY;
        if (undergroundChanged) {
            if (hideOres != lastHideOres) {
                HudFeedback.hideOresToggle(mc, hideOres);
            }
            if (hideStoneVariants != lastHideStoneVariants) {
                HudFeedback.hideStoneVariantsToggle(mc, hideStoneVariants);
            }
            lastHideOres = hideOres;
            lastHideStoneVariants = hideStoneVariants;
            lastUndergroundMinY = undergroundMinY;
            lastUndergroundMaxY = undergroundMaxY;
            RenderState.hideOres = hideOres;
            RenderState.hideStoneVariants = hideStoneVariants;
            RenderState.undergroundMinY = undergroundMinY;
            RenderState.undergroundMaxY = undergroundMaxY;
            // Independent of the bedrock toggle: this effect can be on while
            // "Hide the bedrock" is off, so it must not wait on that flag.
            RerenderHelper.rerenderAll(mc);
            Configs.INSTANCE.save();
        }
    }

    /**
     * Servers give their extra worlds other names ("minecraft:resource"), but
     * those are still generated as an Overworld, with the same bedrock and ores.
     */
    private static boolean isOverworld(Level level) {
        return level.dimension() == Level.OVERWORLD
                || level.dimensionTypeRegistration().is(BuiltinDimensionTypes.OVERWORLD);
    }

    /** Track dimension and the player-overlap exception. */
    private void updateDimensionAndOverlap(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null) {
            RenderState.overworld = false;
            lastOverworld = false;
            if (RenderState.overlap.length != 0) {
                RenderState.overlap = new long[0];
                lastOverlap = RenderState.overlap;
            }
            overlapActive = false;
            overlapMessageTimer = 0;
            return;
        }

        boolean overworld = isOverworld(mc.level);
        RenderState.overworld = overworld;

        // Sections meshed before we first learned the dimension (or right after
        // walking through a portal into the Overworld) were baked with the real
        // bedrock showing. Force those back through the mixin once on entry.
        boolean anyEffectActive = RenderState.enabled || RenderState.hideOres || RenderState.hideStoneVariants;
        if (overworld && !lastOverworld && anyEffectActive) {
            RerenderHelper.rerenderAll(mc);
        }
        lastOverworld = overworld;

        long[] overlap = (RenderState.enabled && overworld)
                ? OverlapTracker.compute(player)
                : new long[0];

        if (!Arrays.equals(overlap, lastOverlap)) {
            lastOverlap = overlap;
            RenderState.overlap = overlap;
            RerenderHelper.rerenderAround(mc, player.chunkPosition().x(), player.chunkPosition().z());
        }

        boolean nowActive = overlap.length > 0;
        if (nowActive) {
            // Keep the "this is intentional" blurb visible while it lasts by
            // refreshing it before the action bar fades.
            if (!overlapActive || overlapMessageTimer <= 0) {
                HudFeedback.overlapActive(mc);
                overlapMessageTimer = 40;
            } else {
                overlapMessageTimer--;
            }
        } else {
            overlapMessageTimer = 0;
        }
        overlapActive = nowActive;
    }
}
