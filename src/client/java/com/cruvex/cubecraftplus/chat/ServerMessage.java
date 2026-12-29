package com.cruvex.cubecraftplus.chat;

import com.google.gson.annotations.SerializedName;
import org.jetbrains.annotations.Nullable;

/** A regex for a whole message CubeCraft sends on its own; the type is null when this version doesn't know it. */
public record ServerMessage(@Nullable Type type, String pattern) {

    public enum Type {
        @SerializedName("announcement") ANNOUNCEMENT,
        @SerializedName("welcome") WELCOME
    }
}
