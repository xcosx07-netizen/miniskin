package com.minime;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class MiniMe implements ModInitializer {
    private static final double SIZE = 0.5;      // حجم الشخصية
    private static final double DISTANCE = 1.5;  // كم تبعد عنك

    private static class Mini {
        UUID id;
        double x, y, z;
        float yaw;
        int cooldown;
    }

    private final Map<UUID, Mini> minis = new HashMap<>();

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                tick(server, player);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            remove(server, handler.player);
            minis.remove(handler.player.getUUID());
        });
    }

    private void tick(MinecraftServer server, ServerPlayer player) {
        Mini mini = minis.computeIfAbsent(player.getUUID(), k -> new Mini());
        if (mini.cooldown > 0) mini.cooldown--;

        if (!player.isAlive() || player.isSpectator()) {
            if (mini.id != null) {
                remove(server, player);
                mini.id = null;
            }
            return;
        }

        Entity entity = mini.id == null ? null : player.level().getEntity(mini.id);
        if (entity == null || !entity.isAlive()) {
            if (mini.cooldown == 0) spawn(server, player, mini);
            return;
        }

        double dx = player.getX() - mini.x;
        double dz = player.getZ() - mini.z;
        double dist = Math.sqrt(dx * dx + dz * dz);

        if (dist > 16) {
            mini.x = player.getX();
            mini.y = player.getY();
            mini.z = player.getZ();
        } else {
            if (dist > DISTANCE) {
                double step = Math.min((dist - DISTANCE) * 0.25, 0.8);
                mini.x += dx / dist * step;
                mini.z += dz / dist * step;
            }
            mini.y += (player.getY() - mini.y) * 0.35;
        }
        if (dist > 0.3) mini.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));

        run(server, String.format(Locale.ROOT, "execute at %s run tp %s %.3f %.3f %.3f %.1f 0",
                player.getStringUUID(), mini.id, mini.x, mini.y, mini.z, mini.yaw));
        entity.setYHeadRot(mini.yaw);
        entity.setYBodyRot(mini.yaw);
    }

    private void spawn(MinecraftServer server, ServerPlayer player, Mini mini) {
        remove(server, player);
        mini.id = UUID.randomUUID();
        mini.cooldown = 20;
        mini.x = player.getX();
        mini.y = player.getY();
        mini.z = player.getZ();

        long most = mini.id.getMostSignificantBits();
        long least = mini.id.getLeastSignificantBits();
        String uuid = "[I;" + (int) (most >> 32) + "," + (int) most + ","
                + (int) (least >> 32) + "," + (int) least + "]";

        run(server, "execute at " + player.getStringUUID() + " run summon minecraft:mannequin ~ ~ ~ {"
                + "UUID:" + uuid
                + ",profile:{name:\"" + player.getGameProfile().name() + "\"}"
                + ",Tags:[\"" + tag(player) + "\"]"
                + ",immovable:1b,hide_description:1b,Invulnerable:1b,NoGravity:1b,Silent:1b"
                + ",attributes:[{id:\"minecraft:scale\",base:" + SIZE + "}]}");
    }

    private void remove(MinecraftServer server, ServerPlayer player) {
        run(server, "kill @e[type=minecraft:mannequin,tag=" + tag(player) + "]");
    }

    private static String tag(ServerPlayer player) {
        return "minime_" + player.getStringUUID().replace("-", "");
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), command);
    }
}
