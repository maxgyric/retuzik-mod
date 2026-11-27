#!/usr/bin/env bash
# Друкує лише сигнатури (javap), щоб звіряти API Minecraft 1.21.1 + NeoForge. Без коду.
JAR=build/moddev/artifacts/neoforge-21.1.267.jar
CP="$JAR"
p() { echo "===== $1"; javap -cp "$CP" -p "$1" 2>&1 | grep -vE "^\s*(private|static \{)" | cut -c1-220 | head -${2:-120}; }
p net.minecraft.client.gui.Font 120 | grep -E "drawInBatch|split|width|lineHeight|DisplayMode"
p net.minecraft.client.renderer.entity.EntityRenderer 80 | grep -E "render|getFont|entityRenderDispatcher|shouldShowName|NameTag"
p net.minecraft.client.renderer.entity.EntityRenderDispatcher 80 | grep -E "camera|distanceToSqr"
p net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener
p net.neoforged.neoforge.event.AddReloadListenerEvent
p net.minecraft.network.syncher.EntityDataSerializers 80 | grep -E "STRING|INT |LONG|COMPONENT"
p net.minecraft.world.entity.player.Player 600 | grep -E "displayClientMessage|sendSystemMessage|hurtTime|getLastDamageSource|isDeadOrDying"
p net.minecraft.world.level.Level 400 | grep -E "dimension\(\)|getBiome"
p net.minecraft.world.level.LevelReader 200 | grep -E "getBiome"
