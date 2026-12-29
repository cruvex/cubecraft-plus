package com.cruvex.cubecraftplus.gui.tab;

import com.cruvex.cubecraftplus.CubeCraftPlusClient;
import com.cruvex.cubecraftplus.config.ModConfig;
import com.cruvex.cubecraftplus.gui.screen.ConfigScreen;
import com.cruvex.cubecraftplus.gui.widget.DropdownWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.net.URI;
import java.util.List;
import java.util.Locale;

/** Mod-wide settings, and small features that don't warrant a tab of their own. */
public class GeneralTab extends ConfigTab {

    private static final String LANG_PREFIX = "cubecraftplus.general.";
    private static final URI DISCORD = URI.create("https://cubecraftplus.net/discord");
    private static final Identifier DISCORD_ICON = Identifier.fromNamespaceAndPath(CubeCraftPlusClient.MOD_ID, "icon/discord");

    public GeneralTab(ConfigScreen screen, ModConfig config) {
        super(screen);

        ModConfig.ChestFinderConfig chestFinder = config.chestFinder;
        list.addHeader(Component.translatable(LANG_PREFIX + "chestfinder.title"));

        CycleButton<Boolean> highlight = toggle(LANG_PREFIX + "chestfinder.highlight",
                LANG_PREFIX + "chestfinder.highlight.tooltip",
                chestFinder.highlight, value -> chestFinder.highlight = value);
        // Greyed out while the finder itself is off, the highlight only drawing with it
        highlight.active = chestFinder.enabled;

        list.addBig(toggle(LANG_PREFIX + "chestfinder", LANG_PREFIX + "chestfinder.tooltip",
                chestFinder.enabled, value -> {
                    chestFinder.enabled = value;
                    highlight.active = value;
                }));
        list.addBig(highlight);

        ModConfig.ChatConfig chat = config.chat;
        list.addHeader(Component.translatable(LANG_PREFIX + "chat.title"));
        list.addBig(toggle(LANG_PREFIX + "chat.hideannouncements", LANG_PREFIX + "chat.hideannouncements.tooltip",
                chat.hideAnnouncements, value -> chat.hideAnnouncements = value),
                SpriteIconButton.builder(Component.translatable(LANG_PREFIX + "chat.report"),
                                ConfirmLinkScreen.confirmLink(screen, DISCORD, true), true)
                        .sprite(DISCORD_ICON, 12, 9)
                        .size(BUTTON_HEIGHT, BUTTON_HEIGHT)
                        .withTootip()
                        .build());
        list.addBig(toggle(LANG_PREFIX + "chat.hidewelcome", LANG_PREFIX + "chat.hidewelcome.tooltip",
                chat.hideWelcome, value -> chat.hideWelcome = value));

        ModConfig.ItemCooldownsConfig itemCooldowns = config.itemCooldowns;
        list.addHeader(Component.translatable(LANG_PREFIX + "itemcooldowns.title"));
        list.addBig(toggle(LANG_PREFIX + "itemcooldowns", LANG_PREFIX + "itemcooldowns.tooltip",
                itemCooldowns.enabled, value -> itemCooldowns.enabled = value));

        ModConfig.PartySplitConfig partySplit = config.partySplit;
        list.addHeader(Component.translatable(LANG_PREFIX + "partysplit.title"));
        DropdownWidget<ModConfig.PartySplitConfig.MapChoice> map = dropdown(
                Component.translatable(LANG_PREFIX + "partysplit.map"),
                List.of(ModConfig.PartySplitConfig.MapChoice.values()), partySplit.map,
                choice -> Component.translatable(LANG_PREFIX + "partysplit.map." + choice.name().toLowerCase(Locale.ROOT)),
                choice -> partySplit.map = choice);
        map.active = partySplit.action == ModConfig.PartySplitConfig.Action.REQUEUE;
        list.addBig(dropdown(
                Component.translatable(LANG_PREFIX + "partysplit.action"),
                List.of(ModConfig.PartySplitConfig.Action.values()), partySplit.action,
                action -> Component.translatable(LANG_PREFIX + "partysplit.action." + action.name().toLowerCase(Locale.ROOT)),
                action -> {
                    partySplit.action = action;
                    map.active = action == ModConfig.PartySplitConfig.Action.REQUEUE;
                }));
        list.addBig(map);

        ModConfig.UpdateCheckConfig updateCheck = config.updateCheck;
        list.addHeader(Component.translatable(LANG_PREFIX + "update.title"));
        list.addBig(toggle(LANG_PREFIX + "update", LANG_PREFIX + "update.tooltip",
                updateCheck.enabled, value -> updateCheck.enabled = value));
    }

    @Override
    public Component getTabTitle() {
        return Component.translatable(LANG_PREFIX + "title");
    }
}
