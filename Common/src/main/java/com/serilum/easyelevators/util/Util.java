package com.serilum.easyelevators.util;

import com.mojang.datafixers.util.Pair;
import com.natamus.collective.functions.BlockFunctions;
import com.natamus.collective.functions.ConfigFunctions;
import com.serilum.easyelevators.config.ConfigHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;
import java.util.*;

public class Util {
	public static boolean isElevatorBlock(Level level, BlockPos blockPos) {
		Block block = level.getBlockState(blockPos).getBlock();
		if (isListedAsElevatorBlock(level, block)) {
			return true;
		}

		return isListedAsElevatorBlock(level, getUnweatheredUnwaxedCopper(block));
	}
	public static boolean isListedAsElevatorBlock(Level level, Block block) {
		return ConfigFunctions.isInIdList(ConfigHandler.elevatorBlocks, BlockFunctions.getBlockId(level, block));
	}
	@SuppressWarnings("deprecation")
	public static Block getUnweatheredUnwaxedCopper(Block block) {
		Block unwaxedBlock = HoneycombItem.WAX_OFF_BY_BLOCK.get().getOrDefault(block, block);
		return WeatheringCopper.getFirst(unwaxedBlock);
	}
	public static boolean isElevatorChain(Level level, BlockPos blockPos) {
		Block block = level.getBlockState(blockPos).getBlock();
		if (ConfigFunctions.isInIdList(ConfigHandler.elevatorChains, BlockFunctions.getBlockId(level, block))) {
			return true;
		}

		return isIronChainListedByItsOldId(block);
	}
	public static boolean isIronChainListedByItsOldId(Block block) {
		return block.equals(Blocks.IRON_CHAIN) && ConfigFunctions.isInIdList(ConfigHandler.elevatorChains, "minecraft:chain");
	}

	public static boolean isJumpingWithoutRoomAbove(ServerPlayer player, double newY) {
		if (!player.getLastClientInput().jump()) {
			return false;
		}

		if (player.isPassenger() || player.getAbilities().flying) {
			return false;
		}

		return newY == player.getY();
	}

	public static Pair<BlockPos, BlockPos> getElevatorData(Level level, Player player, BlockPos blockPos) {
		if (level.getBlockState(blockPos).isCollisionShapeFullBlock(level, blockPos)) {
			return null;
		}

		if (!isElevatorBlock(level, blockPos.below())) {
			return null;
		}

		BlockPos currentElevatorPos = blockPos.below().immutable();

		int elevatorSize = calculateElevatorSize(level, currentElevatorPos);
		if (elevatorSize < ConfigHandler.minimumElevatorSize) {
			return null;
		}

		Pair<BlockPos, BlockPos> elevatorData = null;
		if (!ConfigHandler.elevatorMustBeConnectedViaChains) {
			elevatorData = getChainlessElevatorAboveAndBelow(level, currentElevatorPos);
		}
		else {
			elevatorData = getChainElevatorAboveAndBelow(level, findChainPositionAbove(level, currentElevatorPos), findChainPositionBelow(level, currentElevatorPos));
		}

		if (elevatorData != null) {
			int aboveSize = elevatorData.getFirst() != null ? calculateElevatorSize(level, elevatorData.getFirst()) : 0;
			int belowSize = elevatorData.getSecond() != null ? calculateElevatorSize(level, elevatorData.getSecond()) : 0;

			if (aboveSize < ConfigHandler.minimumElevatorSize && belowSize < ConfigHandler.minimumElevatorSize) {
				return null;
			}

			elevatorData = Pair.of(aboveSize < ConfigHandler.minimumElevatorSize ? null : elevatorData.getFirst(),
									belowSize < ConfigHandler.minimumElevatorSize ? null : elevatorData.getSecond());
		}

		return elevatorData;
	}

	private static Pair<BlockPos, BlockPos> getChainElevatorAboveAndBelow(Level level, @Nullable BlockPos aboveChain, @Nullable BlockPos belowChain) {
		return Pair.of(findChainElevator(level, aboveChain, true), findChainElevator(level, belowChain, false));
	}

	private static Pair<BlockPos, BlockPos> getChainlessElevatorAboveAndBelow(Level level, BlockPos elevatorPos) {
		return Pair.of(findChainlessElevator(level, elevatorPos, true), findChainlessElevator(level, elevatorPos, false));
	}

	public static Vec3 getFinalElevatorVec(Level level, BlockPos elevatorPos, Vec3 playerVec) {
		BlockPos landingPos = BlockPos.containing(playerVec.x, elevatorPos.getY(), playerVec.z);
		if (!isElevatorBlock(level, landingPos)) {
			return new Vec3(elevatorPos.getX(), elevatorPos.getY() + 1 + getHeightOfBlockOnTop(level, elevatorPos), elevatorPos.getZ());
		}

		return new Vec3(playerVec.x, landingPos.getY() + 1 + getHeightOfBlockOnTop(level, landingPos), playerVec.z);
	}

	public static double getHeightOfBlockOnTop(Level level, BlockPos elevatorPos) {
		BlockPos abovePos = elevatorPos.above();
		if (isElevatorChain(level, abovePos)) {
			return 0;
		}

		VoxelShape collisionShape = level.getBlockState(abovePos).getCollisionShape(level, abovePos);
		if (collisionShape.isEmpty()) {
			return 0;
		}

		return collisionShape.max(Direction.Axis.Y);
	}


	private static @Nullable BlockPos findChainPositionAbove(Level level, BlockPos blockPos) {
		return findChainPosition(level, blockPos, 0, 1);
	}

	private static @Nullable BlockPos findChainPositionBelow(Level level, BlockPos blockPos) {
		return findChainPosition(level, blockPos, 0, -1);
	}

	private static @Nullable BlockPos findChainPosition(Level level, BlockPos blockPos, int... yOffsets) {
		int size = ConfigHandler.maximumElevatorSize;
		int range = (size % 2 == 0) ? size / 2 : (size - 1) / 2;

		for (int yOffset : yOffsets) {
			for (BlockPos aroundPos : BlockPos.betweenClosed(
					blockPos.getX() - 2, blockPos.getY() + yOffset, blockPos.getZ() - 2,
					blockPos.getX() + 2, blockPos.getY() + yOffset, blockPos.getZ() + 2)) {
				if (isElevatorChain(level, aroundPos)) {
					return aroundPos.immutable();
				}
			}
		}
		return null;
	}

	private static @Nullable BlockPos findChainElevator(Level level, @Nullable BlockPos chainPos, boolean searchAbove) {
		if (chainPos == null) {
			return null;
		}

		BlockPos currentChainPos = chainPos.immutable();
		while (isElevatorChain(level, searchAbove ? currentChainPos.above() : currentChainPos.below())) {
			currentChainPos = (searchAbove ? currentChainPos.above() : currentChainPos.below()).immutable();
		}

		BlockPos possibleElevatorPos = searchAbove ? currentChainPos.above() : currentChainPos.below();
		if (isElevatorBlock(level, possibleElevatorPos)) {
			return possibleElevatorPos.immutable();
		}

		return null;
	}


	private static @Nullable BlockPos findChainlessElevator(Level level, BlockPos elevatorPos, boolean searchAbove) {
		BlockPos currentPos = elevatorPos.immutable();
		int direction = searchAbove ? 1 : -1;

		for (int i = 1; i <= ConfigHandler.maximumChainlessElevatorHeight; i++) {
			BlockPos nextPos = currentPos.offset(0, i * direction, 0);
			if (isElevatorBlock(level, nextPos)) {
				return nextPos.immutable();
			}
		}

		return null;
	}


	public static int calculateElevatorSize(Level level, BlockPos startPos) {
		Block targetBlock = level.getBlockState(startPos).getBlock();
		if (!isElevatorBlock(level, startPos)) {
			return 0;
		}

		Set<BlockPos> visited = new HashSet<>();
		Queue<BlockPos> queue = new LinkedList<>();
		queue.add(startPos);
		visited.add(startPos);

		while (!queue.isEmpty()) {
			BlockPos current = queue.poll();

			for (BlockPos neighbor : new BlockPos[]{
					current.north(), current.south(),
					current.east(), current.west()}) {

				if (!visited.contains(neighbor) && isElevatorBlock(level, neighbor)) {
					visited.add(neighbor);
					queue.add(neighbor);
				}
			}
		}

		return findLargestSquare(visited);
	}

	private static int findLargestSquare(Set<BlockPos> visited) {
		int maxSize = 0;

		for (BlockPos pos : visited) {
			int size = 1;
			boolean squareFound;

			do {
				squareFound = true;

				for (int x = 0; x < size; x++) {
					for (int y = 0; y < size; y++) {
						BlockPos checkPos = pos.offset(x, 0, y);
						if (!visited.contains(checkPos)) {
							squareFound = false;
							break;
						}
					}
					if (!squareFound) {
						break;
					}
				}

				if (squareFound) {
					maxSize = Math.max(maxSize, size);
					size++;
				}

			} while (squareFound);
		}

		return maxSize;
	}
}
