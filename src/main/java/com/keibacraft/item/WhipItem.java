package com.keibacraft.item;

import com.keibacraft.config.KeibaConfig;
import com.keibacraft.entity.RacehorseEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** ムチ。競走馬に乗って右クリックすると、少しの間だけ加速する (スタミナを消費)。 */
public class WhipItem extends Item {
    public WhipItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getVehicle() instanceof RacehorseEntity horse) {
            if (!level.isClientSide) {
                if (horse.tryWhip()) {
                    player.getCooldowns().addCooldown(this, KeibaConfig.SERVER.whipCooldownTicks.get());
                }
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("競走馬に乗って右クリックでムチを入れる").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("(ムチのキーでも使えます)").withStyle(ChatFormatting.DARK_GRAY));
    }
}
