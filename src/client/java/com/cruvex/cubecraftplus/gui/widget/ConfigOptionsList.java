package com.cruvex.cubecraftplus.gui.widget;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Scrollable options list laid out like vanilla's OptionsList, which is hard-wired to OptionsSubScreen. */
public class ConfigOptionsList extends ContainerObjectSelectionList<ConfigOptionsList.AbstractEntry> {

    private static final int ITEM_HEIGHT = 25;
    private static final int ROW_WIDTH = 310;
    private static final int WIDGET_GAP = 4;
    private static final int LINE_HEIGHT = 9;

    private final Screen screen;

    public ConfigOptionsList(Minecraft minecraft, Screen screen, int width, int height, int y) {
        super(minecraft, width, height, y, ITEM_HEIGHT);
        this.centerListVertically = false;
        this.screen = screen;
    }

    public void addHeader(Component text) {
        // One text line above a section, where vanilla's OptionsList pads two
        int paddingTop = this.children().isEmpty() ? 0 : LINE_HEIGHT;
        this.addEntry(new HeaderEntry(this.screen, text, paddingTop), paddingTop + LINE_HEIGHT + 4);
    }

    /** Adds a single widget spanning the full row width. */
    public void addBig(AbstractWidget widget) {
        widget.setWidth(ROW_WIDTH);
        this.addEntry(new WidgetEntry(this.screen, List.of(widget)));
    }

    /** Adds a widget filling the row up to a small button at its end. */
    public void addBig(AbstractWidget widget, AbstractWidget button) {
        widget.setWidth(ROW_WIDTH - WIDGET_GAP - button.getWidth());
        this.addEntry(new WidgetEntry(this.screen, List.of(widget, button)));
    }

    @Override
    public int getRowWidth() {
        return ROW_WIDTH;
    }

    protected abstract static class AbstractEntry extends ContainerObjectSelectionList.Entry<AbstractEntry> {
    }

    protected static class WidgetEntry extends AbstractEntry {
        private final Screen screen;
        private final List<AbstractWidget> widgets;

        WidgetEntry(Screen screen, List<AbstractWidget> widgets) {
            this.screen = screen;
            this.widgets = widgets;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
            int x = this.screen.width / 2 - ROW_WIDTH / 2;
            for (AbstractWidget widget : this.widgets) {
                widget.setPosition(x, this.getContentY());
                widget.extractRenderState(graphics);
                x += widget.getWidth() + WIDGET_GAP;
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return this.widgets;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return this.widgets;
        }
    }

    protected static class HeaderEntry extends AbstractEntry {
        private final Screen screen;
        private final int paddingTop;
        private final StringWidget widget;

        HeaderEntry(Screen screen, Component text, int paddingTop) {
            this.screen = screen;
            this.paddingTop = paddingTop;
            this.widget = new StringWidget(text, screen.getFont());
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
            this.widget.setPosition(this.screen.width / 2 - ROW_WIDTH / 2, this.getContentY() + this.paddingTop);
            this.widget.extractRenderState(graphics);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(this.widget);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(this.widget);
        }
    }
}
