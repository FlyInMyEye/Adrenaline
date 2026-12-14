package net.fly.adrenaline.client;

import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class ClientVersionAccess {

    private ClientVersionAccess() {
    }

    static Screen messageScreen(Component message) {
        return new GenericMessageScreen(message);
    }

    static ResourceLocation resourceLocation(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

}
