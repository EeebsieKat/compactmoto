package net.eeebsiekat.compactmoto;

import com.google.common.collect.ImmutableBiMap;
import net.createmod.catnip.lang.Lang;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Rotation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Shared helpers for the compact chain drive, modelled after
 * CreateTransmission's TransmissionChainHelpers: the side/direction mapping
 * enums used by the block, the block entity and the visuals, plus the
 * rotation math the renderers need.
 */
public class CompactChainDriveHelpers {

    private CompactChainDriveHelpers() {}

    /**
     * The full model rotation for a chain block entity: the base rotation
     * for its FACING, further rotated toward the connected side so the loop
     * points where the run goes.
     */
    public static Quaternionf getRotation(CompactChainDriveBlockEntity be) {
        Direction facing = be.getBlockState().getValue(CompactChainDriveBlock.FACING);
        Quaternionf rotation = getBlockRotation(facing);

        if (CompactChainDriveBlock.isConnected(be.getBlockState())) {
            ChainSide side =
                    be.getBlockState().getValue(CompactChainDriveBlock.CONNECTION_SIDE);
            Quaternionf connectionRotation =
                    new Quaternionf().fromAxisAngleRad(facing.getOpposite().step(), (float) side.getRotationAngle());
            rotation = connectionRotation.mul(rotation);
        }

        return rotation;
    }

    /**
     * The base model rotation that puts the north-facing chain model onto
     * the given face, identical to CT.
     */
    public static Quaternionf getBlockRotation(Direction facing) {
        Quaternionf rotation = new Quaternionf();
        Direction up = Direction.UP;

        Vector3f vecFacing = facing.step().normalize();
        Vector3f vecUp = up.step().normalize();

        if (facing == Direction.UP)
            rotation = new Quaternionf().fromAxisAngleDeg(1, 0, 0, 90);
        else if (facing == Direction.DOWN)
            rotation = new Quaternionf().fromAxisAngleDeg(1, 0, 0, -90);
        else
            rotation = rotation.lookAlong(vecFacing, vecUp);

        // Fix for wrong axis alignment on the east/west faces, same as CT.
        if (facing == Direction.WEST || facing == Direction.EAST)
            rotation = rotation.invert();

        return rotation;
    }

    /**
     * Enum representing the connection types of a compact chain drive:
     * nothing, a run of fellow chains, or a sprocket (wheel/engine/belt).
     */
    public enum ConnectionType implements StringRepresentable {
        NONE, CHAIN, SPROCKET;

        @Override
        public String getSerializedName() {
            return Lang.asId(name());
        }
    }

    /**
     * Record representing a connection of a compact chain drive block.
     */
    public record ChainConnection(ChainSide side, ConnectionType type) {}

    /**
     * Enum representing the sides (perpendicular directions relative to
     * FACING) of all possible neighbours of the chain. Each side doubles as
     * the loop rotation angle (radians) used by the visuals.
     */
    public enum ChainSide implements StringRepresentable {
        TOP(Math.PI * 0.5), RIGHT(0), BOTTOM(Math.PI * 1.5), LEFT(Math.PI);

        private final double rotationAngle;

        ChainSide(double rotationAngle) {
            this.rotationAngle = rotationAngle;
        }

        public double getRotationAngle() {
            return rotationAngle;
        }

        @Override
        public String getSerializedName() {
            return Lang.asId(name());
        }

        public static ChainSide opposite(ChainSide side) {
            return switch (side) {
                case TOP -> BOTTOM;
                case RIGHT -> LEFT;
                case BOTTOM -> TOP;
                case LEFT -> RIGHT;
            };
        }

        public static ChainSide rotate(ChainSide side, Rotation rotation) {
            if (rotation == Rotation.NONE)
                return side;
            else if (rotation == Rotation.COUNTERCLOCKWISE_90)
                return rotate(opposite(side), Rotation.CLOCKWISE_90);
            else if (rotation == Rotation.CLOCKWISE_180)
                return opposite(side);

            return switch (side) {
                case TOP -> RIGHT;
                case RIGHT -> BOTTOM;
                case BOTTOM -> LEFT;
                case LEFT -> TOP;
            };
        }

        public static ChainSide[] valuesFrom(ChainSide startingSide, boolean excludeStarting) {
            if (startingSide == LEFT && !excludeStarting)
                return values();

            // Split values at startingSide and merge them in reverse order.
            List<ChainSide> sides = new ArrayList<>(Arrays.asList(values())
                    .subList(startingSide.ordinal() + 1, values().length));
            List<ChainSide> beforeStarting = Arrays.asList(values())
                    .subList(0, startingSide.ordinal() + (excludeStarting ? 0 : 1));
            sides.addAll(beforeStarting);

            return sides.toArray(new ChainSide[0]);
        }
    }

    /**
     * Enum that converts side values and direction values based on the
     * direction the chain is facing.
     */
    public enum ChainDirection implements StringRepresentable {
        DOWN(Direction.DOWN, ImmutableBiMap.of(ChainSide.TOP, Direction.NORTH, ChainSide.RIGHT, Direction.EAST, ChainSide.BOTTOM, Direction.SOUTH, ChainSide.LEFT, Direction.WEST)),
        UP(Direction.UP, ImmutableBiMap.of(ChainSide.TOP, Direction.SOUTH, ChainSide.RIGHT, Direction.EAST, ChainSide.BOTTOM, Direction.NORTH, ChainSide.LEFT, Direction.WEST)),
        NORTH(Direction.NORTH, ImmutableBiMap.of(ChainSide.TOP, Direction.UP, ChainSide.RIGHT, Direction.EAST, ChainSide.BOTTOM, Direction.DOWN, ChainSide.LEFT, Direction.WEST)),
        SOUTH(Direction.SOUTH, ImmutableBiMap.of(ChainSide.TOP, Direction.UP, ChainSide.RIGHT, Direction.WEST, ChainSide.BOTTOM, Direction.DOWN, ChainSide.LEFT, Direction.EAST)),
        WEST(Direction.WEST, ImmutableBiMap.of(ChainSide.TOP, Direction.UP, ChainSide.RIGHT, Direction.NORTH, ChainSide.BOTTOM, Direction.DOWN, ChainSide.LEFT, Direction.SOUTH)),
        EAST(Direction.EAST, ImmutableBiMap.of(ChainSide.TOP, Direction.UP, ChainSide.RIGHT, Direction.SOUTH, ChainSide.BOTTOM, Direction.DOWN, ChainSide.LEFT, Direction.NORTH));

        public final Direction direction;
        private final ImmutableBiMap<ChainSide, Direction> directionMap;

        ChainDirection(Direction direction, ImmutableBiMap<ChainSide, Direction> directionMap) {
            this.direction = direction;
            this.directionMap = directionMap;
        }

        public static ChainDirection of(Direction direction) {
            return switch (direction) {
                case DOWN -> DOWN;
                case UP -> UP;
                case NORTH -> NORTH;
                case SOUTH -> SOUTH;
                case WEST -> WEST;
                case EAST -> EAST;
            };
        }

        public Direction.Axis getAxis() {
            return direction.getAxis();
        }

        public Direction getDirectionFromSide(ChainSide side) {
            return directionMap.get(side);
        }

        public ChainSide getSideFromDirection(Direction direction) {
            return directionMap.inverse().get(direction);
        }

        @Override
        public String getSerializedName() {
            return Lang.asId(name());
        }
    }
}
