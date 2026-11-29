package com.keibacraft.item;

import com.keibacraft.race.RaceManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** スターター旗。右クリックで近くの競馬場のレースを始める (しゃがみながらで出走登録)。 */
public class StarterFlagItem extends Item {
    public StarterFlagItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            RaceManager.useStarterFlag(serverPlayer);
            player.getCooldowns().addCooldown(this, 20);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("右クリック: 近くの競馬場でレースを始める").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("競走馬に乗って右クリック: 受付中のレースに出走登録").withStyle(ChatFormatting.GRAY));
    }
}
