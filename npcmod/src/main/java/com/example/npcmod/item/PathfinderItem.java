package com.example.npcmod.item;

import com.example.npcmod.NpcMod;
import com.example.npcmod.RouteStore;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.LiteralText;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Путеводитель. ПКМ по блоку — добавить точку (блок над кликнутой гранью).
 * Shift+ПКМ — сохранить маршрут. Имя маршрута = имя предмета (переименуйте в наковальне), иначе routeN.
 * Точки хранятся в NBT предмета ("P": int[] x,y,z,...).
 */
public class PathfinderItem extends Item {
    public PathfinderItem(Settings settings) { super(settings); }

    @Override
    public ActionResult useOnBlock(ItemUsageContext ctx) {
        PlayerEntity p = ctx.getPlayer();
        if (p == null) return ActionResult.PASS;
        if (ctx.getWorld().isClient) return ActionResult.SUCCESS;
        ServerPlayerEntity sp = (ServerPlayerEntity) p;
        if (!NpcMod.canEdit(sp)) {
            sp.sendMessage(new LiteralText("§cНет прав"), true);
            return ActionResult.FAIL;
        }
        ItemStack st = ctx.getStack();
        if (sp.isSneaking()) {
            finish(sp, st);
            return ActionResult.SUCCESS;
        }
        BlockPos pos = ctx.getBlockPos().offset(ctx.getSide());
        CompoundTag tag = st.getOrCreateTag();
        int[] a = tag.getIntArray("P");
        int[] n = Arrays.copyOf(a, a.length + 3);
        n[a.length] = pos.getX();
        n[a.length + 1] = pos.getY();
        n[a.length + 2] = pos.getZ();
        tag.putIntArray("P", n);
        sp.sendMessage(new LiteralText("§aТочка #" + (n.length / 3) + ": " + pos.getX() + " " + pos.getY() + " " + pos.getZ()
                + "  §7(Shift+ПКМ — сохранить)"), true);
        return ActionResult.SUCCESS;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity p, Hand hand) {
        ItemStack st = p.getStackInHand(hand);
        if (p.isSneaking()) {
            if (!world.isClient && p instanceof ServerPlayerEntity && NpcMod.canEdit((ServerPlayerEntity) p)) {
                finish((ServerPlayerEntity) p, st);
            }
            return TypedActionResult.success(st);
        }
        return TypedActionResult.pass(st);
    }

    private void finish(ServerPlayerEntity p, ItemStack st) {
        CompoundTag tag = st.getTag();
        int[] a = tag == null ? new int[0] : tag.getIntArray("P");
        if (a.length < 3) {
            p.sendMessage(new LiteralText("§cНет точек: кликайте ПКМ по земле"), true);
            return;
        }
        List<int[]> pts = new ArrayList<>();
        for (int i = 0; i + 2 < a.length; i += 3) pts.add(new int[]{a[i], a[i + 1], a[i + 2]});
        String name;
        if (st.hasCustomName()) {
            name = st.getName().getString().trim().replaceAll("[^\\p{L}\\p{N}_\\-]", "_");
            if (name.isEmpty()) name = "route";
        } else {
            int i = RouteStore.names().size() + 1;
            while (RouteStore.has("route" + i)) i++;
            name = "route" + i;
        }
        RouteStore.put(name, pts);
        st.removeSubTag("P");
        p.sendMessage(new LiteralText("§aМаршрут «" + name + "» сохранён (" + pts.size() + " точек)"), true);
    }
}
