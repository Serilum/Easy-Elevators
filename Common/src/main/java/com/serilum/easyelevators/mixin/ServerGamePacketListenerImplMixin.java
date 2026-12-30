package com.serilum.easyelevators.mixin;

import com.serilum.easyelevators.events.ElevatorEvents;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ServerGamePacketListenerImpl.class, priority = 1001)
public class ServerGamePacketListenerImplMixin {
	@Shadow public ServerPlayer player;
	@Shadow private Vec3 awaitingPositionFromClient;
	@Unique private boolean easyElevators$wasOnGround;

	@Inject(method = "handleMovePlayer(Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V", shift = At.Shift.AFTER))
	public void handleMovePlayer(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
		if (awaitingPositionFromClient != null) {
			return;
		}

		boolean leftGround = easyElevators$wasOnGround && !packet.isOnGround();
		easyElevators$wasOnGround = packet.isOnGround();

		if (leftGround) {
			ElevatorEvents.onLeaveGround(player.level(), player, packet.getY(player.getY()));
		}
	}

	@Inject(method = "handleAcceptTeleportPacket(Lnet/minecraft/network/protocol/game/ServerboundAcceptTeleportationPacket;)V", at = @At(value = "TAIL"))
	public void handleAcceptTeleportPacket(ServerboundAcceptTeleportationPacket packet, CallbackInfo ci) {
		// The client answers a teleport as if it is in the air, which is not a jump.
		easyElevators$wasOnGround = false;
	}
}
