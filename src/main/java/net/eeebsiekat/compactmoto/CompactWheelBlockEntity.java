package net.eeebsiekat.compactmoto;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.api.math.OrientedBoundingBox3d;
import dev.ryanhcode.sable.api.physics.force.ForceTotal;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertyHelper;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.createmod.catnip.data.Couple;
import net.createmod.catnip.data.Iterate;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Vector3d;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;

@SuppressWarnings("deprecation")
public class CompactWheelBlockEntity extends KineticBlockEntity implements BlockEntitySubLevelActor {

    /** All wheels with queued forces; flushed once per physics tick. */
    private static final Collection<CompactWheelBlockEntity> QUEUED_WHEELS = new HashSet<>();

    /** Suspension rest extension, in blocks — matches Offroad/LNL tuning. */
    private static final double MAX_EXTENSION = 0.65;
    /** Extra reach beyond the tire edge to still register contact. */
    private static final double CONTACT_RANGE = 0.25;
    private static final double SIDE_GRIP = 0.35;
    /** Rolling resistance when the wheel has no power. */
    private static final double IDLE_DRAG = 0.3;
    /** Drive force coefficient — Offroad uses 1.75. */
    private static final double DRIVE_FORCE = 1.75;
    /** Maximum steering angle: ±30° (pi/4 * 2/3), like Offroad. */
    private static final double MAX_STEER = Math.PI / 4 * (2.0 / 3.0);

    @Nullable
    protected SubLevel subLevel;
    protected Direction.Axis axis = Direction.Axis.Y;
    protected Vec3 center;

    // --- client-side animation state ---
    protected double lastAngle;
    protected double angle;
    protected double angularVelocity;
    protected double touchingFriction = 1;
    protected double extension = MAX_EXTENSION;

    // --- steering ---
    protected double lastChasingYaw;
    protected double chasingYaw;
    protected int clientSteeringSignal;
    protected int lastServerSteeringSignal;

    // --- cast geometry ---
    protected List<Couple<Vec3>> castPoints = new ArrayList<>();
    protected final Vector3d side = new Vector3d(1, 0, 0);

    @Nullable
    private TerrainCastResult contact;
    private long contactedAt = Long.MIN_VALUE;

    // --- force buffering ---
    private final Vector3d queuedForcePos = new Vector3d();
    private final Vector3d queuedForce = new Vector3d();
    private final ForceTotal forceTotal = new ForceTotal();

    public CompactWheelBlockEntity(BlockPos pos, BlockState state) {
        super(CompactMoto.COMPACT_WHEEL_BE.get(), pos, state);
        updateStates(state);
        update();
    }

    /** Flushed from the Sable physics tick event registered in {@link CompactMoto}. */
    public static void applyAllBatchedForces() {
        for (var be : QUEUED_WHEELS)
            if (!be.isRemoved())
                be.applyBatchedForces();
        QUEUED_WHEELS.clear();
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        super.tick();
        if (level == null)
            return;

        // Track which sub-level (vehicle) we are mounted on
        if (Sable.HELPER.getContaining(this) instanceof SubLevel containing
                && (subLevel == null || !subLevel.getUniqueId().equals(containing.getUniqueId())))
            subLevel = containing;

        // Steering angle chase (both sides, for smooth visuals)
        lastChasingYaw = chasingYaw;
        chasingYaw = Mth.lerp(0.4, chasingYaw, computeYaw());

        // Visual spin: chase the kinetic RPM (radians per tick), damped by the brake signal
        lastAngle = angle;
        float speed = getSpeed();
        double rpt = speed * Math.PI * 2 / 60 / 20
                * (15 - level.getSignal(worldPosition.above(), Direction.UP)) / 15.0;
        angularVelocity = Mth.lerp(0.2, angularVelocity, rpt);
        angle += angularVelocity;
    }

    // ------------------------------------------------------------------ steering

    private double computeYaw() {
        int signal = getSteeringSignal();
        return signal == 0 ? 0 : -signal / 15.0 * MAX_STEER;
    }

    protected int getSteeringSignal() {
        if (level == null)
            return 0;
        if (level.isClientSide)
            return clientSteeringSignal;

        // Either the axle sides or front/back can steer
        var other = axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
        int signal = Mth.clamp(signalDifference(axis) + signalDifference(other), -15, 15);

        if (signal != lastServerSteeringSignal) {
            lastServerSteeringSignal = signal;
            sendData(); // keep the client's steering chase in sync
        }
        return signal;
    }

    private int signalDifference(Direction.Axis along) {
        var positive = Direction.fromAxisAndDirection(along, Direction.AxisDirection.POSITIVE);
        var negative = positive.getOpposite();
        return level.getSignal(worldPosition.relative(positive), positive)
                - level.getSignal(worldPosition.relative(negative), negative);
    }

    // ------------------------------------------------------------------ physics

    @Override
    public void sable$physicsTick(ServerSubLevel subLevel, RigidBodyHandle handle, double timeStep) {
        if (level == null || level.isClientSide || this.subLevel == null)
            return;

        queuedForcePos.set(center.x, center.y, center.z);
        forceTotal.reset();

        contact = nearestContact();
        contactedAt = level.getGameTime();
        if (contact == null) {
            extension = MAX_EXTENSION;
            return;
        }

        var reach = contact.maxExtension();
        extension = reach;
        if (reach > castRange()) {
            extension = MAX_EXTENSION;
            return;
        }

        // Suspension scaled by the vehicle's mass above this wheel
        var normalMass = 1 / subLevel.getMassTracker().getInverseNormalMass(queuedForcePos, OrientedBoundingBox3d.UP);
        var scaling = Math.min(normalMass / 10, 1) * 10;
        var strengthMul = 20 * scaling;
        var stiffness = 400 * scaling;
        var damping = Math.min(1.2 * Math.sqrt(stiffness * normalMass), normalMass / timeStep);
        var radius = getContactRadius();
        var springLength = Mth.clamp((MAX_EXTENSION / 6) + extension - radius, 0, MAX_EXTENSION);

        var localVelocity = contactVelocity(contact);
        var normal = new Vector3d(contact.hitNormal());
        queuedForce.zero();
        touchingFriction = fudgeFriction(contact.friction);

        if (reach <= MAX_EXTENSION + radius + CONTACT_RANGE) {
            // --- suspension: spring + damper along the contact normal ---
            queuedForce.fma(
                    ((MAX_EXTENSION - springLength) * stiffness - localVelocity.dot(normal) * damping) * timeStep,
                    normal);

            // --- braking: redstone above the wheel ---
            var brakeStrength = level.getSignal(worldPosition.above(), Direction.UP) / 15.0;
            var surfaceBraking = Math.min(touchingFriction, 1);
            var rolling = 0.075 + brakeStrength * 0.3;
            var traction = getSpeed() == 0 ? 1 : (rolling + 0.225) / rolling;
            var brakingFrictionStrength = (getSpeed() == 0 ? IDLE_DRAG + brakeStrength : rolling * traction) * surfaceBraking;

            // Steered forward/side axes: rotate around local up by the steering yaw
            var sideD = new Vector3d(side).rotateY(chasingYaw);
            var forwardD = new Vector3d(side).cross(normal);
            if (forwardD.lengthSquared() > 1.0E-8) {
                forwardD.normalize().rotateY(chasingYaw);
                // --- drive: Create RPM -> forward traction impulse ---
                // Positive speed about the +axis drives the vehicle along +forward
                // (right-hand rule), so the sign needs no axis-dependent flip.
                queuedForce.fma(
                        (localVelocity.dot(forwardD) * -brakingFrictionStrength * strengthMul * timeStep)
                                + (getSpeed() * (1 - brakeStrength) * surfaceBraking * traction * DRIVE_FORCE * timeStep),
                        forwardD);
            }

            // --- lateral grip: kill side-slip ---
            var sideMass = 1 / subLevel.getMassTracker().getInverseNormalMass(queuedForcePos, sideD);
            queuedForce.fma(-localVelocity.dot(sideD) * sideMass * SIDE_GRIP * Math.min(touchingFriction, 1), sideD);
        }

        forceTotal.applyImpulseAtPoint(subLevel, queuedForcePos, queuedForce);
        QUEUED_WHEELS.add(this);
    }

    private void applyBatchedForces() {
        if (!(Sable.HELPER.getContaining(this) instanceof ServerSubLevel sub))
            return;
        RigidBodyHandle.of(sub).applyForcesAndReset(forceTotal);
    }

    private static double fudgeFriction(double realValue) {
        return realValue < 1 ? 0.1 + 0.9 * realValue : realValue;
    }

    // ------------------------------------------------------------------ geometry

    /** Visual radius from the block's size. */
    public float getRadius() {
        return ((CompactWheelBlock) getBlockState().getBlock()).getWheelSize().radius();
    }

    /**
     * Radius used for contact/suspension math. Slightly under the visual radius so the
     * tire rests on its tread instead of its visual edge (LNL uses 75%; too much sink
     * looks bad on compact wheels).
     */
    public float getContactRadius() {
        return getRadius() * 0.9f;
    }

    private double castRange() {
        return MAX_EXTENSION + getContactRadius() + CONTACT_RANGE;
    }

    private Vector3d contactVelocity(TerrainCastResult hit) {
        if (subLevel == null)
            return new Vector3d();
        var velocity = Sable.HELPER.getVelocity(level, new Vector3d(center.x, center.y, center.z));
        if (hit.hitSubLevel != null) {
            var surface = new Vector3d();
            Sable.HELPER.getVelocity(level, hit.hitSubLevel, new Vector3d(hit.rawHit.x, hit.rawHit.y, hit.rawHit.z), surface);
            velocity.sub(surface);
        }
        return subLevel.logicalPose().transformNormalInverse(velocity);
    }

    @Nullable
    private TerrainCastResult nearestContact() {
        TerrainCastResult best = null;
        for (var point : castPoints) {
            var hit = computeRaycast(point);
            if (hit != null && (best == null || hit.maxExtension < best.maxExtension))
                best = hit;
        }
        return best;
    }

    @Nullable
    private TerrainCastResult computeRaycast(Couple<Vec3> rayPoint) {
        if (level == null || subLevel == null)
            return null;
        var helper = Sable.HELPER;
        var localStart = center.add(rayPoint.getFirst());
        var localEnd = center.add(rayPoint.getSecond());

        var ws = helper.projectOutOfSubLevel(level, localStart);
        var we = helper.projectOutOfSubLevel(level, localEnd);
        var ctx = new ClipContext(ws, we, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty());
        var ext = (ClipContextExtension) ctx;
        ext.sable$setIgnoredSubLevel(subLevel);

        var ray = level.clip(ctx);
        if (ray.getType() == HitResult.Type.MISS)
            return null;

        var rawHit = ray.getLocation();
        var hitSubLevel = (SubLevelAccess) helper.getContaining(level, rawHit);
        var hitPos = new Vector3d(rawHit.x, rawHit.y, rawHit.z);
        if (hitSubLevel != null)
            hitSubLevel.logicalPose().transformPosition(hitPos);
        subLevel.logicalPose().transformPositionInverse(hitPos);

        var hitNormal = new Vector3d(ray.getDirection().getStepX(), ray.getDirection().getStepY(), ray.getDirection().getStepZ());
        if (hitSubLevel != null)
            hitSubLevel.logicalPose().transformNormal(hitNormal);
        subLevel.logicalPose().transformNormalInverse(hitNormal);
        if (hitNormal.lengthSquared() <= 1.0E-8)
            return null;
        hitNormal.normalize();

        var localHit = new Vec3(hitPos.x, hitPos.y, hitPos.z);
        if (localStart.distanceToSqr(localHit) < 0.0025)
            return null;

        var rayDir = localEnd.subtract(localStart);
        if (rayDir.lengthSqr() <= 1.0E-16)
            return null;

        var castDirection = rayDir.normalize();
        var lean = -(hitNormal.x * castDirection.x + hitNormal.y * castDirection.y + hitNormal.z * castDirection.z);
        if (lean < 0.5)
            return null;
        var maxExtension = localHit.subtract(center).dot(castDirection) * lean;
        if (maxExtension <= 1.0E-5)
            return null;

        var state = level.getBlockState(ray.getBlockPos());
        var friction = (float) PhysicsBlockPropertyHelper.getFriction(state);
        return new TerrainCastResult(localHit, hitSubLevel, friction, maxExtension, hitNormal);
    }

    /** Eight rays: the four axis-perpendicular directions plus the 45° diagonals. */
    private List<Couple<Vec3>> genCastPoints(float startDist, float endDist) {
        startDist = Mth.abs(startDist);
        endDist = Math.max(Mth.abs(endDist), startDist);
        var rayPoints = new ArrayList<Couple<Vec3>>();

        var castDirs = new ArrayList<Vec3>();
        for (var castAxis : new Direction.Axis[] { Direction.Axis.X, Direction.Axis.Y, Direction.Axis.Z }) {
            if (castAxis == axis)
                continue;
            castDirs.add(Vec3.atLowerCornerOf(Direction.fromAxisAndDirection(castAxis, Direction.AxisDirection.POSITIVE).getNormal()));
            castDirs.add(Vec3.atLowerCornerOf(Direction.fromAxisAndDirection(castAxis, Direction.AxisDirection.NEGATIVE).getNormal()));
        }

        for (var diagonal : Iterate.trueAndFalse)
            for (var dir : castDirs) {
                Vec3 start = dir.scale(startDist);
                Vec3 end = dir.scale(endDist);
                if (diagonal) {
                    start = VecHelper.rotate(start, 45, axis);
                    end = VecHelper.rotate(end, 45, axis).normalize().scale(endDist);
                }
                rayPoints.add(Couple.create(start, end));
            }
        return rayPoints;
    }

    // ------------------------------------------------------------------ state sync

    public float getLerpedAngle(float partialTicks) {
        return (float) Mth.lerp(partialTicks, lastAngle, angle);
    }

    public double getLerpedYaw(float partialTicks) {
        return Mth.lerp(partialTicks, lastChasingYaw, chasingYaw);
    }

    @Override
    public void setBlockState(BlockState state) {
        super.setBlockState(state);
        updateStates(state);
    }

    protected void updateStates(@Nullable BlockState state) {
        if (state == null)
            state = getBlockState();
        axis = state.getValue(CompactWheelBlock.AXIS);
    }

    protected void update() {
        center = worldPosition.getCenter();
        var dir = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
        side.set(dir.getStepX(), dir.getStepY(), dir.getStepZ());
        castPoints = genCastPoints(0f, (float) castRange());
    }

    @Override
    public void notifyUpdate() {
        super.notifyUpdate();
        update();
    }

    @Override
    public void setChanged() {
        super.setChanged();
        update();
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(getRadius() + 1);
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (clientPacket)
            tag.putInt("SteeringSignal", lastServerSteeringSignal);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (clientPacket)
            clientSteeringSignal = tag.getInt("SteeringSignal");
        update();
    }

    private record TerrainCastResult(Vec3 rawHit, @Nullable SubLevelAccess hitSubLevel, float friction,
                                     double maxExtension, Vector3d hitNormal) {}
}