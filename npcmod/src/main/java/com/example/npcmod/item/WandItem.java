package com.example.npcmod.item;

import net.minecraft.item.Item;

/** Палочка настройки. Вся логика — в NpcEntity#interactMob (ПКМ по NPC открывает GUI). */
public class WandItem extends Item {
    public WandItem(Settings settings) { super(settings); }
}
