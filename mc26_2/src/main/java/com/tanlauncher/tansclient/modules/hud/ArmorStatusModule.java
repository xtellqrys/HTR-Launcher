package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

public final class ArmorStatusModule extends HudModule {
    private static final int SLOT_WIDTH = 20;
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private final BooleanSetting showDurability = addSetting(
            new BooleanSetting("show-durability", "Show durability", "", true)
    );

    public ArmorStatusModule() {
        super("armor-status", "Armor Status", "Shows equipped armor and remaining durability.", false);
    }

    @Override
    protected int contentWidth(Minecraft client) {
        return SLOT_WIDTH * 4 + 8;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return showDurability.value() ? 32 : 22;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), true);
        if (client.player == null) {
            return;
        }
        for (int slot = 0; slot < ARMOR_SLOTS.length; slot++) {
            ItemStack stack = client.player.getItemBySlot(ARMOR_SLOTS[slot]);
            int x = 4 + slot * SLOT_WIDTH;
            if (!stack.isEmpty()) {
                graphics.item(stack, x, 2);
                graphics.itemDecorations(client.font, stack, x, 2);
                if (showDurability.value() && stack.isDamageableItem()) {
                    int remaining = Math.max(0,
                            (stack.getMaxDamage() - stack.getDamageValue()) * 100 / stack.getMaxDamage());
                    int color = remaining < 20 ? 0xFFFF6B6B : remaining < 50 ? 0xFFFFC45C : 0xFF72C99B;
                    HudDrawing.drawCenteredText(this, client, graphics, remaining + "%",
                            x + 8, 21, color);
                }
            }
            slot++;
        }
    }
}
