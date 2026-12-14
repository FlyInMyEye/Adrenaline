package net.fly.adrenaline.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;

abstract class SettingsListAdapter<E extends ContainerObjectSelectionList.Entry<E>> extends ContainerObjectSelectionList<E> {

    protected SettingsListAdapter(Minecraft minecraft, int width, int height, int top, int bottom, int rowHeight) {
        super(minecraft, width, bottom - top, top, rowHeight);
    }

    void setColumnX(int x) {
        this.setX(x);
    }

    @Override
    public int getRowLeft() {
        return this.getX() + 2;
    }

    @Override
    protected int getScrollbarPosition() {
        return this.getRight() - 8;
    }

    @Override
    protected void renderListBackground(GuiGraphics graphics) {
    }

    @Override
    protected void renderListSeparators(GuiGraphics graphics) {
    }
}
