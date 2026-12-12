package com.manukq.leadphysics.render;

import com.manukq.leadphysics.config.LeadPhysicsConfig;
import com.manukq.leadphysics.physics.RopePoint;
import com.manukq.leadphysics.physics.RopeSimulator;
import com.manukq.leadphysics.state.LeadStateManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class LeadRenderHandler {

    private static final float  DEG_TO_RAD        = 0.017453292f;
    private static final float  RIBBON_HALF_WIDTH = 0.042f;
    private static final float  PRISM_RADIUS      = 0.023f;
    private static final int    ALPHA             = 255;
    private static final int    DARK              = 0x574634;
    private static final int    LIGHT             = 0x7E634A;

    private LeadRenderHandler() {}

    public static void render(Entity entity, Leashable leashable, float tickDelta,
                              PoseStack poseStack, MultiBufferSource buffers, Entity leashHolder) {
        LeadPhysicsConfig config = LeadPhysicsConfig.getInstance();
        if (!config.isEnabled()) return;

        Vec3 startOffset = leashable.getLeashOffset(tickDelta).yRot(-entity.getPreciseBodyRotation(tickDelta) * DEG_TO_RAD);
        Vec3 start   = entity.getPosition(tickDelta).add(startOffset);
        Vec3 realEnd = leashHolder.getRopeHoldPosition(tickDelta);
        UUID id      = entity.getUUID();

        LeadStateManager stateManager = LeadStateManager.getInstance();
        RopeSimulator    simulator    = stateManager.getOrCreate(id, start, realEnd);
        Vec3 effectiveEnd             = stateManager.getEffectiveEnd(id, start, realEnd);
        simulator.update(entity.level(), start, effectiveEnd,
                config.getPhysicsAmplitude(), config.isBlockCollisionEnabled());

        RopePoint[] points = simulator.getPoints();
        if (points == null || points.length < 2) return;

        VertexConsumer buffer = buffers.getBuffer(RenderTypes.leash());
        PoseStack.Pose entry  = poseStack.last();
        Matrix4f       matrix = entry.pose();
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();

        BlockPos startLightPos = BlockPos.containing(start);
        BlockPos endLightPos   = BlockPos.containing(realEnd);
        int startBlockLight = entity.level()     .getBrightness(LightLayer.BLOCK, startLightPos);
        int endBlockLight   = leashHolder.level().getBrightness(LightLayer.BLOCK, endLightPos);
        int startSkyLight   = entity.level()     .getBrightness(LightLayer.SKY,   startLightPos);
        int endSkyLight     = leashHolder.level().getBrightness(LightLayer.SKY,   endLightPos);

        int    n       = points.length;
        Vec3[] centers = new Vec3[n];
        for (int i = 0; i < n; i++) {
            centers[i] = new Vec3(points[i].x, points[i].y, points[i].z);
        }

        if (config.isThreeDimensional()) {
            render3D(buffer, entry, matrix, camera, centers, n,
                    startBlockLight, endBlockLight, startSkyLight, endSkyLight);
        } else {
            render2D(buffer, entry, matrix, camera, centers, n,
                    startBlockLight, endBlockLight, startSkyLight, endSkyLight);
        }
    }

    private static void render2D(VertexConsumer buffer, PoseStack.Pose entry, Matrix4f matrix,
                                 Vec3 camera, Vec3[] centers, int n,
                                 int startBlockLight, int endBlockLight,
                                 int startSkyLight,   int endSkyLight) {

        Vec3 globalToCam = camera.subtract(centers[n / 2]).normalize();
        if (globalToCam.lengthSqr() < 1e-8) {
            globalToCam = new Vec3(0, 0, 1);
        }

        Vec3[] sides = new Vec3[n];
        for (int i = 0; i < n; i++) {
            Vec3 tangent;
            if (i == 0)        tangent = centers[1].subtract(centers[0]);
            else if (i == n-1) tangent = centers[n-1].subtract(centers[n-2]);
            else               tangent = centers[i+1].subtract(centers[i-1]);

            if (tangent.lengthSqr() < 1e-8) tangent = new Vec3(1, 0, 0);
            else tangent = tangent.normalize();

            Vec3 side = tangent.cross(globalToCam);

            if (side.lengthSqr() < 1e-8) {
                side = tangent.cross(new Vec3(0, 1, 0));
                if (side.lengthSqr() < 1e-8) side = tangent.cross(new Vec3(0, 0, 1));
            }

            sides[i] = side.normalize().scale(RIBBON_HALF_WIDTH);
        }

        for (int i = 0; i < n - 1; i++) {
            Vec3 a = centers[i];
            Vec3 b = centers[i + 1];
            if (a.distanceToSqr(b) < 1e-8) continue;

            float p0 = (float) i       / (n - 1);
            float p1 = (float) (i + 1) / (n - 1);
            int light0 = new Brightness(
                    Mth.lerpInt(p0, startBlockLight, endBlockLight),
                    Mth.lerpInt(p0, startSkyLight,   endSkyLight)).pack();
            int light1 = new Brightness(
                    Mth.lerpInt(p1, startBlockLight, endBlockLight),
                    Mth.lerpInt(p1, startSkyLight,   endSkyLight)).pack();
            int color = (i & 1) == 0 ? DARK : LIGHT;

            renderRibbonSegment(buffer, entry, matrix, camera,
                    a, b, sides[i], sides[i + 1], light0, light1, color);
        }
    }

    private static void renderRibbonSegment(VertexConsumer buffer, PoseStack.Pose entry, Matrix4f matrix,
                                            Vec3 camera, Vec3 a, Vec3 b,
                                            Vec3 sideA, Vec3 sideB,
                                            int light0, int light1, int color) {
        Vec3 midPoint = a.add(b).scale(0.5);
        Vec3 normal   = camera.subtract(midPoint).normalize();

        Vec3 a0 = a.add(sideA).subtract(camera);
        Vec3 a1 = a.subtract(sideA).subtract(camera);
        Vec3 b0 = b.add(sideB).subtract(camera);
        Vec3 b1 = b.subtract(sideB).subtract(camera);

        quad(buffer, entry, matrix, a0, a1, b1, b0, normal, light0, light1, color);
        quad(buffer, entry, matrix, b0, b1, a1, a0, normal.scale(-1.0), light1, light0, color);
    }

    private static void render3D(VertexConsumer buffer, PoseStack.Pose entry, Matrix4f matrix,
                                 Vec3 camera, Vec3[] centers, int n,
                                 int startBlockLight, int endBlockLight,
                                 int startSkyLight,   int endSkyLight) {

        int count = 1;
        for (int i = 1; i < n; i++) {
            if (centers[i].distanceToSqr(centers[count - 1]) >= 1e-8) centers[count++] = centers[i];
        }
        if (count < 2) return;
        n = count;
        Vec3[] tangents = new Vec3[n];
        Vec3 direction = centers[1].subtract(centers[0]).normalize();
        tangents[0] = direction;
        for (int k = 1; k < n - 1; k++) {
            Vec3 next = centers[k + 1].subtract(centers[k]).normalize();
            Vec3 tangent = direction.add(next);
            tangents[k] = tangent.lengthSqr() < 1e-8 ? direction : tangent.normalize();
            direction = next;
        }
        tangents[n - 1] = direction;
        Vec3[] frameA = new Vec3[n];
        Vec3[] frameB = new Vec3[n];
        Vec3 ref = Math.abs(tangents[0].y) > 0.9 ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
        Vec3 axisA0 = tangents[0].cross(ref);
        if (axisA0.lengthSqr() < 1e-8) axisA0 = tangents[0].cross(new Vec3(1, 0, 0));
        axisA0    = axisA0.normalize();
        frameA[0] = axisA0;
        frameB[0] = tangents[0].cross(axisA0).normalize();

        for (int k = 1; k < n; k++) {
            Vec3 t  = tangents[k];
            Vec3 fa = frameA[k - 1].subtract(t.scale(frameA[k - 1].dot(t)));
            if (fa.lengthSqr() < 1e-8) fa = tangents[k - 1].cross(t);
            if (fa.lengthSqr() < 1e-8) fa = t.cross(frameB[k - 1]);
            if (fa.lengthSqr() < 1e-8) {
                Vec3 fb2 = Math.abs(t.y) > 0.9 ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
                fa = t.cross(fb2);
            }
            fa = fa.normalize();
            if (fa.dot(frameA[k - 1]) < 0) fa = fa.scale(-1);
            frameA[k] = fa;
            Vec3 fb = t.cross(fa);
            frameB[k] = fb.lengthSqr() < 1e-8 ? frameB[k - 1] : fb.normalize();
        }
        Vec3[] a = section(centers[0].subtract(camera), frameA[0], frameB[0]);
        for (int i = 0; i < n - 1; i++) {
            Vec3[] b = section(centers[i + 1].subtract(camera), frameA[i + 1], frameB[i + 1]);
            float p0 = (float) i       / (n - 1);
            float p1 = (float) (i + 1) / (n - 1);
            int light0 = new Brightness(
                    Mth.lerpInt(p0, startBlockLight, endBlockLight),
                    Mth.lerpInt(p0, startSkyLight,   endSkyLight)).pack();
            int light1 = new Brightness(
                    Mth.lerpInt(p1, startBlockLight, endBlockLight),
                    Mth.lerpInt(p1, startSkyLight,   endSkyLight)).pack();
            int color = (i & 1) == 0 ? DARK : LIGHT;

            for (int j = 0; j < 4; j++) {
                int next = (j + 1) % 4;
                Vec3 normal = b[j].subtract(a[next]).cross(b[next].subtract(a[j])).normalize();
                vertex(buffer, entry, matrix, a[j], light0, normal, color);
                vertex(buffer, entry, matrix, a[j], light0, normal, color);
                vertex(buffer, entry, matrix, a[next], light0, normal, color);
                vertex(buffer, entry, matrix, b[j], light1, normal, color);
                vertex(buffer, entry, matrix, b[next], light1, normal, color);
                vertex(buffer, entry, matrix, b[next], light1, normal, color);
            }
            a = b;
        }
    }

    private static Vec3[] section(Vec3 center, Vec3 frameA, Vec3 frameB) {
        Vec3 a = frameA.scale(PRISM_RADIUS);
        Vec3 b = frameB.scale(PRISM_RADIUS);
        return new Vec3[] {
                center.add(a).add(b), center.add(a).subtract(b),
                center.subtract(a).subtract(b), center.subtract(a).add(b)
        };
    }

    private static void quad(VertexConsumer buffer, PoseStack.Pose entry, Matrix4f matrix,
                             Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4,
                             Vec3 normal, int light0, int light1, int color) {
        vertex(buffer, entry, matrix, p1, light0, normal, color);
        vertex(buffer, entry, matrix, p2, light0, normal, color);
        vertex(buffer, entry, matrix, p3, light1, normal, color);
        vertex(buffer, entry, matrix, p4, light1, normal, color);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose entry, Matrix4f matrix,
                               Vec3 pos, int light, Vec3 normal, int color) {
        buffer.addVertex(matrix, (float) pos.x, (float) pos.y, (float) pos.z)
                .setColor((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, ALPHA)
                .setLight(light)
                .setNormal(entry, (float) normal.x, (float) normal.y, (float) normal.z);
    }
}
