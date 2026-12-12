package com.manukq.leadphysics;

import com.manukq.leadphysics.config.LeadPhysicsConfig;
import com.manukq.leadphysics.config.LeadPhysicsConfigScreen;
import com.manukq.leadphysics.state.LeadStateManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;

public final class LeadPhysicsClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        LeadPhysicsConfig.getInstance().load();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
                ClientCommandManager.literal("leadphysics").then(ClientCommandManager.literal("config").executes(command -> {
                    Minecraft client = command.getSource().getClient();
                    client.schedule(() -> client.gui.setScreen(LeadPhysicsConfigScreen.create(null)));
                    return 1;
                }))));
        ClientTickEvents.END_LEVEL_TICK.register(world -> LeadStateManager.getInstance().tick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> LeadStateManager.getInstance().clear());
    }
}
