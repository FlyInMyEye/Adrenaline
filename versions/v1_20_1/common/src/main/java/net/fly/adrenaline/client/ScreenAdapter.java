package net.fly.adrenaline.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

abstract class ScreenAdapter extends Screen {

    protected ScreenAdapter(Component title) {
        super(title);
    }

    protected void tickSearch(EditBox search) {
        search.tick();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        this.renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, delta);
    }
}
