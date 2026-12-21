package com.cruvex.cubecraftplus.commands;

import com.cruvex.cubecraftplus.update.UpdateChecker;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.util.ArrayList;
import java.util.List;

/** Labelled rows for chat, with a button that copies them as plain text for a bug report. */
final class DebugReport {

    private final String title;
    private final List<Component> rows = new ArrayList<>();
    private final StringBuilder copyText = new StringBuilder();

    DebugReport(String name) {
        title = "CubeCraft+ " + UpdateChecker.installedVersion() + ", Minecraft " + UpdateChecker.minecraftVersion() + ": " + name;
        copyText.append(title);
    }

    DebugReport row(String label, String value) {
        return row(label, value, value);
    }

    /** For a value that is too private or too long to be the same in chat and in the copied text. */
    DebugReport row(String label, String chatValue, String copyValue) {
        rows.add(formatRow(label, chatValue));
        copyText.append('\n').append(label).append(": ").append(copyValue);
        return this;
    }

    int send(FabricClientCommandSource source) {
        source.sendFeedback(Component.literal(title).withStyle(ChatFormatting.GOLD));
        rows.forEach(source::sendFeedback);
        source.sendFeedback(Component.literal(" [Copy]").withStyle(style -> style
                .withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent.CopyToClipboard(copyText.toString()))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Copy this to your clipboard")))));
        return 1;
    }

    static Component formatRow(String label, String value) {
        return Component.literal(" " + label + ": ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(value).withStyle(ChatFormatting.WHITE));
    }
}
