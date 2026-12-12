package com.manukq.leadphysics.config;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class LeadPhysicsConfigScreen {

    private LeadPhysicsConfigScreen() {}

    public static Screen create(Screen parent) {
        LeadPhysicsConfig config = LeadPhysicsConfig.getInstance();
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.literal("LeadPhysics"))
                .setSavingRunnable(config::save);
        ConfigCategory category = builder.getOrCreateCategory(Component.literal("Lead physics settings"));
        ConfigEntryBuilder entries = builder.entryBuilder();
        category.addEntry(entries.startBooleanToggle(Component.literal("Mod Enabled"), config.isEnabled())
                .setDefaultValue(true)
                .setSaveConsumer(config::setEnabled)
                .build());
        category.addEntry(entries.startEnumSelector(Component.literal("Lead Render"), LeadPhysicsConfig.RenderMode.class, config.getRenderMode())
                .setEnumNameProvider(mode -> Component.literal(mode == LeadPhysicsConfig.RenderMode.TWO_D ? "2D" : "3D"))
                .setDefaultValue(LeadPhysicsConfig.RenderMode.THREE_D)
                .setSaveConsumer(config::setRenderMode)
                .build());
        category.addEntry(entries.startBooleanToggle(Component.literal("Block Collision"), config.isBlockCollisionEnabled())
                .setDefaultValue(true)
                .setSaveConsumer(config::setBlockCollision)
                .build());
        category.addEntry(entries.startDoubleField(Component.literal("Physics Strength"), config.getPhysicsAmplitude())
                .setMin(0.0).setMax(3.0)
                .setDefaultValue(1.0)
                .setSaveConsumer(config::setPhysicsAmplitude)
                .build());
        return builder.build();
    }
}
