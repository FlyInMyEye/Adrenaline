package net.fly.adrenaline.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class ClientVersionAccess {

    static final ResourceLocation PANEL_TEXTURE = resourceLocation("minecraft", "textures/gui/menu_background.png");

    private ClientVersionAccess() {
    }

    static Screen messageScreen(Component message) {
        return new GenericMessageScreen(message);
    }

    static ResourceLocation resourceLocation(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    static void renderBackground(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        screen.renderBackground(graphics, mouseX, mouseY, delta);
    }
}
