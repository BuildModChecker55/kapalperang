package id.kapalperang.client;

import id.kapalperang.KapalPerang;
import id.kapalperang.WarshipEntity;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

public class KapalPerangClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(KapalPerang.WARSHIP, ShipRenderer::new);
        EntityRendererRegistry.register(KapalPerang.RIVAL, ShipRenderer::new);
        EntityRendererRegistry.register(KapalPerang.SHELL, FlyingItemEntityRenderer::new);

        KeyBinding[] keys = {
                key("gun", GLFW.GLFW_KEY_R), key("missile", GLFW.GLFW_KEY_V), key("torpedo", GLFW.GLFW_KEY_B)
        };
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || !(client.player.getVehicle() instanceof WarshipEntity)) return;
            for (int i = 0; i < keys.length; i++) {
                if (keys[i].isPressed()) {
                    var buf = PacketByteBufs.create();
                    buf.writeByte(i);
                    ClientPlayNetworking.send(KapalPerang.FIRE_PACKET, buf);
                }
            }
        });
        HudRenderCallback.EVENT.register((ctx, delta) -> radar(ctx));
    }

    private static KeyBinding key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.kapalperang." + name, InputUtil.Type.KEYSYM, code, "category.kapalperang"));
    }

    // Peta radar: atas = arah haluan
    private static void radar(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null
                || !(mc.player.getVehicle() instanceof WarshipEntity ship)) return;
        int cx = ctx.getScaledWindowWidth() - 52, cy = 52, size = 44;
        ctx.fill(cx - size, cy - size, cx + size, cy + size, 0xB0002010);
        ctx.fill(cx, cy - size, cx + 1, cy + size, 0x4022FF88);
        ctx.fill(cx - size, cy, cx + size, cy + 1, 0x4022FF88);
        double yaw = Math.toRadians(ship.getYaw());
        double sin = Math.sin(yaw), cos = Math.cos(yaw);
        for (Entity e : mc.world.getEntities()) {
            int color;
            if (e.getType() == KapalPerang.RIVAL) color = 0xFFFF3030;
            else if (e.getType() == KapalPerang.WARSHIP) color = 0xFF30D0FF;
            else if (e instanceof HostileEntity) color = 0xFFFFD030;
            else continue;
            double dx = e.getX() - ship.getX(), dz = e.getZ() - ship.getZ();
            double right = -dx * cos - dz * sin, ahead = -dx * sin + dz * cos;
            int px = cx + (int) MathHelper.clamp(right * size / 96, -size + 2, size - 2);
            int py = cy - (int) MathHelper.clamp(ahead * size / 96, -size + 2, size - 2);
            ctx.fill(px - 1, py - 1, px + 2, py + 2, color);
        }
        ctx.drawTextWithShadow(mc.textRenderer, "HP " + (int) ship.getHealth(),
                cx - size, cy + size + 4, 0xFFFFFF);
        ctx.drawTextWithShadow(mc.textRenderer, "R meriam  V misil  B torpedo",
                8, ctx.getScaledWindowHeight() - 60, 0xFFFFFF);
    }
}
