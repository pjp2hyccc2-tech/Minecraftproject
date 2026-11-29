package com.keibacraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** 馬券 (購入の記念に渡される。払い戻しは自動で所持金に入る) */
public class BettingTicketItem extends Item {
    public static final String TAG_RACE = "KeibaRace";
    public static final String TAG_BET = "KeibaBet";
    public static final String TAG_AMOUNT = "KeibaAmount";
    public static final String TAG_ODDS = "KeibaOdds";

    public BettingTicketItem(Item.Properties properties) {
        super(properties);
    }

    public static void write(ItemStack stack, String race, String bet, int amount, String odds) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putString(TAG_RACE, race);
        tag.putString(TAG_BET, bet);
        tag.putInt(TAG_AMOUNT, amount);
        tag.putString(TAG_ODDS, odds);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(TAG_BET)) {
            tooltip.add(Component.literal(tag.getString(TAG_RACE)).withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.literal(tag.getString(TAG_BET)).withStyle(ChatFormatting.YELLOW));
            tooltip.add(Component.literal(tag.getInt(TAG_AMOUNT) + "円  " + tag.getString(TAG_ODDS) + "倍").withStyle(ChatFormatting.WHITE));
        } else {
            tooltip.add(Component.literal("馬券を買うともらえる記念品").withStyle(ChatFormatting.GRAY));
        }
    }
}
