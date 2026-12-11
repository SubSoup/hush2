package com.subsoup.hush2.client;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;

public class Hush2ConfigScreen extends Screen {
    private final Screen parent;
    private int page = 0;

    public Hush2ConfigScreen(Screen parent) {
        super(Component.literal("Hush 2 settings"));
        this.parent = parent;
    }

    private static class PercentSlider extends AbstractSliderButton {
        private final String label;
        private final IntConsumer onChange;

        PercentSlider(int x, int y, int w, int h, String label, int percent, IntConsumer onChange) {
            super(x, y, w, h, Component.empty(), percent / 100.0);
            this.label = label;
            this.onChange = onChange;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            if (label == null) return;
            setMessage(Component.literal(label + ": " + Math.round(this.value * 100) + "%"));
        }

        @Override
        protected void applyValue() {
            if (onChange != null) onChange.accept((int) Math.round(this.value * 100));
        }
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        Hush2Config.Fx[] all = Hush2Config.Fx.values();
        int rowsPerCol = Math.max(1, (this.height - 62 - 40) / 24);
        int perPage = rowsPerCol * 2;
        int pages = (all.length + perPage - 1) / perPage;
        if (page >= pages) page = pages - 1;
        if (page < 0) page = 0;

        StringWidget title = new StringWidget(cx - 150, 10, 300, 9,
            Component.literal("Hush 2 settings  (page " + (page + 1) + "/" + pages + ")"), this.font);
        addRenderableWidget(title);

        // master slider and fade box
        addRenderableWidget(new PercentSlider(cx - 155, 32, 150, 20, "Master",
            Hush2Config.master(), Hush2Config::setMaster));
        addRenderableWidget(new StringWidget(cx + 5, 38, 95, 9,
            Component.literal("Fade (seconds)"), this.font));
        EditBox fade = new EditBox(this.font, cx + 102, 32, 53, 20, Component.literal("Fade seconds"));
        fade.setValue(String.valueOf(Hush2Config.fadeSeconds()));
        fade.setResponder(s -> {
            try { Hush2Config.setFadeSeconds(Double.parseDouble(s)); }
            catch (NumberFormatException ignored) {}
        });
        addRenderableWidget(fade);

        // effect sliders, two columns
        int start = page * perPage;
        for (int i = 0; i < perPage && start + i < all.length; i++) {
            Hush2Config.Fx fx = all[start + i];
            int col = i / rowsPerCol;
            int row = i % rowsPerCol;
            addRenderableWidget(new PercentSlider(cx - 155 + col * 160, 62 + row * 24, 150, 20,
                fx.label, Hush2Config.get(fx), v -> Hush2Config.set(fx, v)));
        }

        // bottom buttons
        int by = this.height - 28;
        Button prev = Button.builder(Component.literal("< Prev"), b -> { page--; rebuildWidgets(); })
            .bounds(cx - 155, by, 70, 20).build();
        prev.active = page > 0;
        Button next = Button.builder(Component.literal("Next >"), b -> { page++; rebuildWidgets(); })
            .bounds(cx + 85, by, 70, 20).build();
        next.active = page < pages - 1;
        Button done = Button.builder(Component.literal("Done"), b -> onClose())
            .bounds(cx - 50, by, 100, 20).build();
        addRenderableWidget(prev);
        addRenderableWidget(next);
        addRenderableWidget(done);
    }

    @Override
    public void onClose() {
        Hush2Config.save();
        this.minecraft.gui.setScreen(this.parent);
    }
}