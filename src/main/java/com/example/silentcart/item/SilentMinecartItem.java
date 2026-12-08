package com.example.silentcart.item;

import eu.pb4.polymer.core.api.item.PolymerItem;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.example.silentcart.SilentCartMod;
import com.example.silentcart.entity.SilentMinecartEntity;

/**
 * 静音トロッコの配置アイテム。サーバー側では SilentMinecartEntity をスポーンさせ、
 * クライアントには「バニラのトロッコ」+ ITEM_MODEL コンポーネント（カスタムモデル）として見える。
 * （モデル・テクスチャは Polymer のリソースパック配信でバニラクライアントにも届く）
 *
 * 26.4 で MinecartItem(EntityType, Properties) は廃止され、スポーン対象の型は
 * Item#Properties#spawns（ENTITY_DATA コンポーネント）経由に移った。
 * spawns() は 26.3 には存在しないため単一ソースで使えず、代わりに
 * 配置処理 useOn を自前実装する。手順は 26.3 / 26.4 双方の MinecartItem#useOn
 * + AbstractMinecart#createMinecart と同一で、両バージョンで共通の public API のみを使う
 * （26.3 / 26.4 のマトリクスビルドで単一ソースを維持するため）。
 */
public class SilentMinecartItem extends Item implements PolymerItem {
	public SilentMinecartItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos clickedPos = context.getClickedPos();
		BlockState clickedState = level.getBlockState(clickedPos);

		// レールの上にのみ配置できる（バニラ same）
		if (!clickedState.is(BlockTags.RAILS)) {
			return InteractionResult.FAIL;
		}

		ItemStack stack = context.getItemInHand();

		// レールの形状に応じたスポーン位置（バニラ same）
		RailShape shape = clickedState.getBlock() instanceof BaseRailBlock rail
				? clickedState.getValue(rail.getShapeProperty())
				: RailShape.NORTH_SOUTH;
		double slopeOffset = shape.isSlope() ? 0.5D : 0.0D;
		Vec3 spawnPos = new Vec3(
				clickedPos.getX() + 0.5D,
				clickedPos.getY() + 0.0625D + slopeOffset,
				clickedPos.getZ() + 0.5D);

		// AbstractMinecart#createMinecart と同一の手順で静音トロッコを生成
		// （createMinecart 自体は 26.3 と 26.4 でシグネチャが変わったため自前展開する）
		SilentMinecartEntity cart = SilentCartMod.SILENT_MINECART.create(level, EntitySpawnReason.DISPENSER);
		if (cart == null) {
			return InteractionResult.FAIL;
		}
		cart.setInitialPos(spawnPos.x, spawnPos.y, spawnPos.z);
		EntityType.createDefaultStackConfig(level, stack, context.getPlayer()).apply(cart);
		MinecartBehavior behavior = cart.getBehavior();
		if (behavior instanceof NewMinecartBehavior newBehavior) {
			BlockPos railPos = cart.getCurrentBlockPosOrRailBelow();
			newBehavior.adjustToRails(railPos, level.getBlockState(railPos), true);
		}

		// 設置位置に他のトロッコがいる場合は配置しない（バニラ same）
		if (AbstractMinecart.useExperimentalMovement(level)) {
			AABB box = cart.getBoundingBox();
			for (Entity other : level.getEntities(null, box)) {
				if (other instanceof AbstractMinecart) {
					return InteractionResult.FAIL;
				}
			}
		}

		if (level instanceof ServerLevel serverLevel) {
			serverLevel.addFreshEntity(cart);
			serverLevel.gameEvent(GameEvent.ENTITY_PLACE, clickedPos,
					GameEvent.Context.of(context.getPlayer(), serverLevel.getBlockState(clickedPos.below())));
		}
		stack.shrink(1);
		return InteractionResult.SUCCESS;
	}

	@Override
	public Item getPolymerItem(ItemStack itemStack, PacketContext context) {
		return Items.MINECART;
	}
}
