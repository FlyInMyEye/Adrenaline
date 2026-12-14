package net.fly.adrenaline.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;

abstract class SettingsListAdapter<E extends ContainerObjectSelectionList.Entry<E>> extends ContainerObjectSelectionList<E> {

    protected SettingsListAdapter(Minecraft minecraft, int width, int height, int top, int bottom, int rowHeight) {
        super(minecraft, width, height, top, bottom, rowHeight);
        this.setRenderBackground(false);
        this.setRenderTopAndBottom(false);
        this.setRenderSelection(false);
    }

    void setColumnX(int x) {
        this.setLeftPos(x);
    }

    @Override
    public int getRowLeft() {
        return this.x0 + 2;
    }

    @Override
    protected int getScrollbarPosition() {
        return this.x1 - 8;
    }
}
