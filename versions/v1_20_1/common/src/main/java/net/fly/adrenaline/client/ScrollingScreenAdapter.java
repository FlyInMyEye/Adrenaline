package net.fly.adrenaline.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

abstract class ScrollingScreenAdapter extends ScreenAdapter {

    protected ScrollingScreenAdapter(Component title) {
        super(title);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return this.mouseScrolled(mouseX, mouseY, 0.0D, delta);
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double delta) {
        return super.mouseScrolled(mouseX, mouseY, delta);
    }
}
