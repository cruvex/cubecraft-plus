package com.cruvex.cubecraftplus.gui.tab;

import com.cruvex.cubecraftplus.gui.screen.ConfigScreen;
import com.cruvex.cubecraftplus.gui.widget.ConfigOptionsList;
import com.cruvex.cubecraftplus.gui.widget.DropdownWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.Layout;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** Base for {@link ConfigScreen} tabs, holding the options list and the widget builders; translation keys are passed in full. */
public abstract class ConfigTab implements Tab {

    protected static final int BUTTON_WIDTH = 150;
    protected static final int BUTTON_HEIGHT = 20;

    protected final ConfigScreen screen;
    protected final ConfigOptionsList list;
    private final Layout layout = new GridLayout();

    protected ConfigTab(ConfigScreen screen) {
        this.screen = screen;
        this.list = new ConfigOptionsList(Minecraft.getInstance(), screen, screen.width, screen.height, 0);
    }

    public abstract Component getTabTitle();

    protected CycleButton<Boolean> toggle(String key, boolean initial, Consumer<Boolean> setter) {
        return CycleButton.onOffBuilder(initial)
                .create(0, 0, BUTTON_WIDTH, BUTTON_HEIGHT, Component.translatable(key),
                        (button, value) -> setter.accept(value));
    }

    protected CycleButton<Boolean> toggle(String key, String tooltipKey, boolean initial, Consumer<Boolean> setter) {
        return CycleButton.onOffBuilder(initial)
                .withTooltip(value -> Tooltip.create(Component.translatable(tooltipKey)))
                .create(0, 0, BUTTON_WIDTH, BUTTON_HEIGHT, Component.translatable(key),
                        (button, value) -> setter.accept(value));
    }

    protected <T> DropdownWidget<T> dropdown(Component name, List<T> values, T initial,
                                             Function<T, Component> labelGetter, Consumer<T> setter) {
        DropdownWidget<T> dropdown = new DropdownWidget<>(screen.getFont(), BUTTON_WIDTH, BUTTON_HEIGHT,
                name, values, initial, labelGetter, setter, screen::closeAllDropdowns);
        screen.addDropdown(dropdown);
        return dropdown;
    }

    @Override
    public Component getTabExtraNarration() {
        return Component.empty();
    }

    /** An empty layout: the content is a scrolling list, so the tab bar has nothing to arrange. */
    @Override
    public Layout getLayout() {
        return layout;
    }

    @Override
    public void visitChildren(Consumer<AbstractWidget> consumer) {
        consumer.accept(list);
    }

    @Override
    public void doLayout(ScreenRectangle area) {
        list.updateSizeAndPosition(area.width(), area.height(), area.top());
    }
}
