package id.kapalperang.client;

import com.google.gson.Gson;
import id.kapalperang.KapalPerang;
import id.kapalperang.WarshipEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

// Menggambar mesh dari assets/kapalperang/mesh/ship.json
public class ShipRenderer extends EntityRenderer<WarshipEntity> {
    private static final Identifier WHITE = KapalPerang.id("textures/entity/white.png");
    private static final Mesh MESH = load();

    static class Mesh { int[][] colors; Map<String, Part> parts; }
    static class Part { float[] pivot; float[][] q; }

    private static Mesh load() {
        try (var in = new InputStreamReader(ShipRenderer.class.getResourceAsStream(
                "/assets/kapalperang/mesh/ship.json"), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(in, Mesh.class);
        } catch (Exception e) {
            throw new IllegalStateException("Model kapal gagal dibaca", e);
        }
    }

    public ShipRenderer(EntityRendererFactory.Context ctx) { super(ctx); }

    @Override
    public Identifier getTexture(WarshipEntity ship) { return WHITE; }

    @Override
    public void render(WarshipEntity ship, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider providers, int light) {
        VertexConsumer buf = providers.getBuffer(RenderLayer.getEntityCutoutNoCull(WHITE));
        float body = MathHelper.lerpAngleDegrees(tickDelta, ship.prevBodyYaw, ship.bodyYaw);
        var rider = ship.getFirstPassenger();
        float aim = rider == null ? 0 : MathHelper.wrapDegrees(rider.getYaw(tickDelta) - body);
        boolean front = Math.abs(aim) < 90;
        int overlay = OverlayTexture.getUv(0.0f, ship.hurtTime > 0);

        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - body));
        for (var entry : MESH.parts.entrySet()) {
            Part part = entry.getValue();
            float turn = switch (entry.getKey()) {
                case "gunF" -> front ? -aim : 0;
                case "gunA" -> front ? 0 : -MathHelper.wrapDegrees(aim - 180);
                case "radar" -> (ship.age + tickDelta) * 8;
                default -> 0;
            };
            matrices.push();
            matrices.translate(part.pivot[0], part.pivot[1], part.pivot[2]);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(turn));
            draw(part, buf, matrices, overlay, light, ship.isRival());
            matrices.pop();
        }
        matrices.pop();
        super.render(ship, yaw, tickDelta, matrices, providers, light);
    }

    private void draw(Part part, VertexConsumer buf, MatrixStack matrices,
                      int overlay, int light, boolean rival) {
        Matrix4f pos = matrices.peek().getPositionMatrix();
        Matrix3f nm = matrices.peek().getNormalMatrix();
        for (float[] q : part.q) {
            int[] c = MESH.colors[(int) q[0]];
            // Kapal musuh diberi warna kemerahan
            int g = rival ? c[1] * 62 / 100 : c[1], b = rival ? c[2] * 58 / 100 : c[2];
            float nx = 0, ny = 0, nz = 0;
            for (int i = 0; i < 4; i++) {
                int a = 1 + i * 3, d = 1 + (i + 1) % 4 * 3;
                nx += (q[a + 1] - q[d + 1]) * (q[a + 2] + q[d + 2]);
                ny += (q[a + 2] - q[d + 2]) * (q[a] + q[d]);
                nz += (q[a] - q[d]) * (q[a + 1] + q[d + 1]);
            }
            float len = MathHelper.sqrt(nx * nx + ny * ny + nz * nz);
            if (len < 1.0e-7f) continue;
            for (int i = 1; i < 13; i += 3) {
                buf.vertex(pos, q[i], q[i + 1], q[i + 2]).color(c[0], g, b, 255).texture(0, 0)
                        .overlay(overlay).light(light).normal(nm, nx / len, ny / len, nz / len).next();
            }
        }
    }
}
