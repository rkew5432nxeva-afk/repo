package dev.spawnerhunter;

import baritone.api.IBaritone;
import baritone.api.event.events.RenderEvent;
import baritone.api.event.listener.AbstractGameEventListener;
import baritone.api.pathing.calc.IPath;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * See-through line overlays, drawn from Baritone's render event.
 * Green: current target. Red: other matching spawners. Yellow: cached, mob type unknown.
 * Cyan: path. Blue: blocks dug. Magenta: spawners mined.
 *
 * The line pipeline and RenderType.create are opened up by Fabric API's transitive access wideners.
 */
final class Overlay implements AbstractGameEventListener {
    private static final double MARKER_LIMIT = 160; // farther markers are pulled in so they are not clipped
    private static final float WIDTH = 2.0f;

    private static RenderPipeline pipeline;
    private static RenderType lines;
    private static StagedVertexBuffer buffer;

    private final IBaritone baritone;
    private final HunterProcess process;
    private final HunterConfig config;

    Overlay(IBaritone baritone, HunterProcess process, HunterConfig config) {
        this.baritone = baritone;
        this.process = process;
        this.config = config;
    }

    /** Call during mod initialization so the pipeline is compiled with the game's other shaders. */
    static void register() {
        pipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath("spawnerhunter", "pipeline/overlay_lines"))
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
                .withCull(false)
                .build());
    }

    @Override
    public void onRenderPass(RenderEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!config.overlay || mc.level == null || !process.isIn(mc.level)) {
            return;
        }
        BlockPos current = process.currentTarget();
        List<SpawnerScanner.Spawner> targets = process.visibleTargets();
        Optional<IPath> path = process.isActive() ? baritone.getPathingBehavior().getPath() : Optional.empty();
        if (current == null && targets.isEmpty() && path.isEmpty()
                && process.dugBlocks().isEmpty() && process.minedSpawners().isEmpty()) {
            return;
        }
        if (lines == null) {
            lines = RenderType.create("spawnerhunter_overlay", RenderSetup.builder(pipeline).createRenderSetup());
            buffer = new StagedVertexBuffer(() -> "Spawner Hunter overlay", 256);
        }
        StagedVertexBuffer.Draw draw = buffer.appendDraw(
                DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH, PrimitiveTopology.LINES);
        Pen pen = new Pen((BufferBuilder) buffer.getVertexBuilder(draw), event.getModelViewStack().last(),
                mc.gameRenderer.mainCamera().position());

        for (BlockPos pos : process.dugBlocks()) {
            pen.box(pos, 0xFF3366FF, false);
        }
        for (BlockPos pos : process.minedSpawners()) {
            pen.box(pos, 0xFFFF33FF, false);
        }
        for (SpawnerScanner.Spawner spawner : targets) {
            if (!spawner.pos().equals(current)) {
                pen.box(spawner.pos(), spawner.mob() == null ? 0xFFFFDD00 : 0xFFFF3333, true);
            }
        }
        if (current != null) {
            pen.box(current, 0xFF33FF33, true);
        }
        path.ifPresent(p -> {
            List<? extends BlockPos> steps = p.positions();
            for (int i = 1; i < steps.size(); i++) {
                BlockPos a = steps.get(i - 1);
                BlockPos b = steps.get(i);
                pen.line(a.getX() + 0.5, a.getY() + 0.5, a.getZ() + 0.5,
                        b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 0xFF00FFFF);
            }
        });
        flush(mc, draw);
    }

    private static void flush(Minecraft mc, StagedVertexBuffer.Draw draw) {
        buffer.upload();
        StagedVertexBuffer.ExecuteInfo info = buffer.getExecuteInfo(draw);
        if (info != null) {
            var prepared = lines.prepare();
            RenderTarget target = mc.gameRenderer.mainRenderTarget();
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "Spawner Hunter overlay", target.getColorTextureView(), Optional.empty(),
                    target.getDepthTextureView(), OptionalDouble.empty())) {
                prepared.drawFromBuffer(info, pass);
            }
        }
        buffer.endFrame();
    }

    /** Writes camera-relative line segments. */
    private record Pen(BufferBuilder out, PoseStack.Pose pose, Vec3 camera) {
        /** A block outline. With {@code marker}, a distant box is drawn closer in, in the same direction. */
        void box(BlockPos pos, int argb, boolean marker) {
            double x = pos.getX() + 0.5;
            double y = pos.getY() + 0.5;
            double z = pos.getZ() + 0.5;
            double distance = Math.sqrt(camera.distanceToSqr(x, y, z));
            if (distance > MARKER_LIMIT) {
                if (!marker) {
                    return;
                }
                double scale = MARKER_LIMIT / distance;
                x = camera.x + (x - camera.x) * scale;
                y = camera.y + (y - camera.y) * scale;
                z = camera.z + (z - camera.z) * scale;
            }
            for (int a = -1; a <= 1; a += 2) {
                for (int b = -1; b <= 1; b += 2) {
                    double u = a * 0.5;
                    double v = b * 0.5;
                    line(x - 0.5, y + u, z + v, x + 0.5, y + u, z + v, argb);
                    line(x + u, y - 0.5, z + v, x + u, y + 0.5, z + v, argb);
                    line(x + u, y + v, z - 0.5, x + u, y + v, z + 0.5, argb);
                }
            }
        }

        void line(double x1, double y1, double z1, double x2, double y2, double z2, int argb) {
            double dx = x2 - x1;
            double dy = y2 - y1;
            double dz = z2 - z1;
            double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (length == 0) {
                return;
            }
            vertex(x1, y1, z1, dx / length, dy / length, dz / length, argb);
            vertex(x2, y2, z2, dx / length, dy / length, dz / length, argb);
        }

        private void vertex(double x, double y, double z, double nx, double ny, double nz, int argb) {
            out.addVertex(pose, (float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z))
                    .setColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f,
                            (argb >>> 24) / 255f)
                    .setNormal(pose, (float) nx, (float) ny, (float) nz)
                    .setLineWidth(WIDTH);
        }
    }
}
