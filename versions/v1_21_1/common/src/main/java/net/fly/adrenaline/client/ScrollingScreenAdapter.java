package net.fly.adrenaline.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

abstract class ScrollingScreenAdapter extends Screen {

    protected ScrollingScreenAdapter(Component title) {
        super(title);
    }
}
